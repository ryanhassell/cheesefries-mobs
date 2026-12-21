package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.realisticworldgen.fabric.CaveWaterLife;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** Substitute the biome and, for surface bands, sea level. Placement reads the test level's actual water. */
final class VanillaWaterChecks implements AutoCloseable {
    private final GameTestHelper helper;
    private final BlockPos bed;
    private final LinkedHashMap<BlockPos,BlockState> saved=new LinkedHashMap<>();
    private final List<String> failures=new ArrayList<>();

    private VanillaWaterChecks(GameTestHelper helper) {
        this.helper=helper;
        var center=helper.absolutePos(new BlockPos(3,2,3));
        bed=center.atY(Math.max(center.getY()+12,helper.getLevel().getSeaLevel()-16));
    }
    private void put(int y,BlockState state) {
        var pos=bed.above(y);
        var level=helper.getLevel();
        saved.putIfAbsent(pos,level.getBlockState(pos));
        level.setBlock(pos,state,2);
    }
    private void water(int depth) {
        for(int y=0;y<depth;y++)put(y,Blocks.WATER.defaultBlockState());
        put(depth,Blocks.AIR.defaultBlockState());
        put(depth+1,Blocks.AIR.defaultBlockState());
    }
    private void check(ResourceKey<Biome> biome,int y,boolean expected,String... ids) {
        checkAtSea(helper.getLevel().getSeaLevel(),biome,y,expected,ids);
    }
    private void checkAtSea(int sea,ResourceKey<Biome> biome,int y,boolean expected,String... ids) {
        var level=helper.getLevel();
        var holder=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
        var view=(ServerLevelAccessor)Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->
                        switch(method.getName()) {
                            case "getBiome" -> holder;
                            case "getSeaLevel" -> sea;
                            default -> method.invoke(level,args);
                        });
        for(String id:ids) {
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",id)).orElseThrow();
            var pos=bed.above(y);
            boolean result=SpawnPlacements.isSpawnPositionOk(type,view,pos)
                    &&VanillaWildlife.rules(type,view,EntitySpawnReason.NATURAL,pos,level.getRandom(),()->false);
            if(result!=expected)failures.add(id+" "+biome.identifier()+" offset="+y+" allowed="+result);
        }
    }
    @Override public void close() {
        saved.forEach((pos,state)->helper.getLevel().setBlock(pos,state,2));
    }
    private void verify() {helper.assertTrue(failures.isEmpty(),failures.toString());}

    static void choices(GameTestHelper helper) {
        var registry=helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        int additions=0,reused=0;
        for(var key:registry.registryKeySet()) {
            var path=key.identifier().getPath();
            if(!key.identifier().getNamespace().equals("minecraft"))continue;
            var settings=registry.getOrThrow(key).value().getAttributes().applyModifier(spawns,spawns.defaultValue());
            for(var category:List.of(MobCategory.WATER_AMBIENT,MobCategory.WATER_CREATURE,MobCategory.UNDERGROUND_WATER_CREATURE)) {
                var base=settings.getMobsToSpawn(category);
                var first=VanillaWildlife.biomeChoices(path,category,base,false);
                var again=VanillaWildlife.biomeChoices(path,category,base,false);
                if(first!=base) {
                    additions++;
                    if(first==again)reused++;
                }
                var vanilla=base.unwrap().stream().filter(e->!VanillaWildlife.managed(e.value().type())).toList();
                helper.assertTrue(first.unwrap().stream().filter(e->!VanillaWildlife.managed(e.value().type())).toList()
                        .equals(vanilla),"vanilla weights and order "+path);
                for(String id:VanillaHabitats.ids()) {
                    if(!VanillaHabitats.accepts(id,path))continue;
                    var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",id)).orElseThrow();
                    if(VanillaWildlife.category(type)==category)helper.assertTrue(first.unwrap().stream()
                            .filter(e->e.value().type()==type).count()==1,"exactly one "+id+" in "+path);
                }
            }
        }
        var empty=WeightedList.<SpawnerData>of();
        var river=VanillaWildlife.biomeChoices("river",MobCategory.WATER_AMBIENT,empty,false);
        var ocean=VanillaWildlife.biomeChoices("warm_ocean",MobCategory.WATER_AMBIENT,empty,false);
        helper.assertTrue(!river.isEmpty()&&!ocean.isEmpty()&&!river.equals(ocean),"different waters with a shared empty list");
        helper.assertTrue(VanillaWildlife.biomeChoices("warm_ocean",MobCategory.WATER_AMBIENT,empty,true).isEmpty(),
                "generation remains separate");
        helper.assertTrue(VanillaWildlife.biomeChoices("warm_ocean",MobCategory.WATER_AMBIENT,ocean,false)==ocean,
                "a changed base is revalidated without duplicate additions");
        helper.assertTrue(additions>0&&reused==additions,"reused "+reused+" of "+additions+" changed water tables");
        helper.succeed();
    }
    static void shark(GameTestHelper helper) {
        try(var c=new VanillaWaterChecks(helper)) {
            c.put(-1,Blocks.STONE.defaultBlockState());
            c.water(3);
            c.check(Biomes.WARM_OCEAN,1,false,"whale_shark");
            c.water(20);
            c.check(Biomes.DEEP_LUKEWARM_OCEAN,10,false,"whale_shark");
            // Supply the open surface around this column without writing outside the test.
            var level=helper.getLevel();
            var ocean=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.DEEP_LUKEWARM_OCEAN);
            var open=(ServerLevelAccessor)Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                    new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->{
                        if(method.getName().equals("getBiome"))return ocean;
                        if(method.getName().equals("getBlockState")||method.getName().equals("getFluidState")) {
                            var pos=c.bed.atY(((BlockPos)args[0]).getY());
                            return method.getName().equals("getBlockState")?level.getBlockState(pos):level.getFluidState(pos);
                        }
                        return method.invoke(level,args);
                    });
            helper.assertTrue(VanillaWildlife.rules(WhaleSharkContent.TYPE,open,EntitySpawnReason.NATURAL,
                    c.bed.above(10),level.getRandom(),()->false),"clear 20-block water column");
            c.verify();
        }
        helper.succeed();
    }
    private void cavePool() {
        var level=helper.getLevel();
        var biome=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.DRIPSTONE_CAVES);
        water(3);
        var pos=bed.above();
        for(int light:new int[]{3,4}) {
            // Fix the roof and torch light without waiting for a lighting update in the flat test world.
            var view=(ServerLevelAccessor)Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                    new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                        case "getBiome" -> biome;
                        case "canSeeSky" -> false;
                        case "getBrightness" -> args[0]==LightLayer.BLOCK?light:0;
                        default -> method.invoke(level,args);
                    });
            for(int flow:new int[]{0,2}) {
                put(1,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,flow));
                var fish=CaveWaterLife.BLIND_CAVE_FISH;
                for(var type:List.of(fish,CaveWaterLife.CAVE_OLM)) {
                    boolean allowed=SpawnPlacements.isSpawnPositionOk(type,view,pos)
                            &&VanillaWildlife.rules(type,view,EntitySpawnReason.NATURAL,pos,level.getRandom(),()->false);
                    if(allowed!=(light<=3&&(type==fish||flow==0)))failures.add(type+" light="+light+" flow="+flow);
                }
            }
        }
    }
    static void river(GameTestHelper helper) {
        try(var c=new VanillaWaterChecks(helper)) {
            c.cavePool();
            c.put(-1,Blocks.GRAVEL.defaultBlockState());
            for(int above=1;above<=4;above++) {
                c.water(above+1);
                c.put(0,Blocks.AIR.defaultBlockState());
                c.check(Biomes.RIVER,0,false,"freshwater_mussel");
            }
            c.water(4);
            c.check(Biomes.RIVER,0,true,"freshwater_mussel","crayfish","sculpin","sturgeon");
            c.check(Biomes.RIVER,2,true,"brook_trout","pike","minnow");
            c.check(Biomes.RIVER,2,false,"freshwater_mussel","crayfish","sculpin","sturgeon","reef_shark");
            c.check(Biomes.WARM_OCEAN,2,false,"brook_trout","pike","minnow");
            c.put(-1,Blocks.AIR.defaultBlockState());
            c.check(Biomes.RIVER,0,false,"freshwater_mussel","crayfish","sculpin","sturgeon");
            c.put(-1,Blocks.STONE.defaultBlockState());
            c.check(Biomes.RIVER,0,false,"freshwater_mussel");
            c.water(1);
            c.check(Biomes.RIVER,0,true,"pond_snail");
            c.put(0,Blocks.SEAGRASS.defaultBlockState());
            c.check(Biomes.RIVER,0,false,"pond_snail");
            c.check(Biomes.WARM_OCEAN,0,true,"sea_slug");
            c.check(Biomes.RIVER,0,false,"manatee");
            c.water(2);
            c.check(Biomes.RIVER,1,false,"manatee");
            c.put(0,Blocks.SEAGRASS.defaultBlockState());
            c.check(Biomes.RIVER,1,true,"manatee");
            c.water(8);
            c.put(0,Blocks.SEAGRASS.defaultBlockState());
            c.check(Biomes.MANGROVE_SWAMP,3,true,"manatee");
            c.check(Biomes.MANGROVE_SWAMP,4,false,"manatee");
            c.put(8,Blocks.WATER.defaultBlockState());
            c.check(Biomes.WARM_OCEAN,1,false,"manatee");
            c.verify();
        }
        helper.succeed();
    }
    static void burrows(GameTestHelper helper) {
        try(var c=new VanillaWaterChecks(helper)) {
            c.put(-1,Blocks.STONE.defaultBlockState());
            c.water(4);
            c.check(Biomes.WARM_OCEAN,0,false,"spotted_garden_eel","bobbit_worm");
            c.check(Biomes.WARM_OCEAN,0,true,"decorator_crab","peacock_mantis_shrimp");
            c.put(-1,Blocks.SAND.defaultBlockState());
            c.check(Biomes.WARM_OCEAN,0,true,"spotted_garden_eel","bobbit_worm");
            c.check(Biomes.WARM_OCEAN,1,true,"reef_shark");
            c.water(1);
            c.check(Biomes.WARM_OCEAN,0,false,"spotted_garden_eel","bobbit_worm","decorator_crab","peacock_mantis_shrimp");
            c.check(Biomes.WARM_OCEAN,0,true,"sea_slug");
            c.put(0,Blocks.TUBE_CORAL.defaultBlockState());
            c.check(Biomes.WARM_OCEAN,0,false,"sea_slug");
            c.put(0,Blocks.KELP.defaultBlockState());
            c.check(Biomes.OCEAN,0,false,"sea_slug");
            c.put(0,Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP)
                    .setValue(SlabBlock.WATERLOGGED,true));
            c.check(Biomes.OCEAN,0,false,"sea_slug");
            c.check(Biomes.RIVER,0,false,"pond_snail");
            c.verify();
        }
        helper.succeed();
    }
    static void offshore(GameTestHelper helper) {
        try(var c=new VanillaWaterChecks(helper)) {
            c.put(-1,Blocks.SAND.defaultBlockState());
            c.water(16);
            // Flat test worlds can put sea level below this pool. Leave water one block above the test sea.
            int sea=c.bed.getY()+14;
            c.checkAtSea(sea,Biomes.DEEP_OCEAN,7,false,"flying_fish");
            c.checkAtSea(sea,Biomes.DEEP_OCEAN,8,true,"flying_fish");
            c.checkAtSea(sea,Biomes.WARM_OCEAN,14,true,"flying_fish");
            c.checkAtSea(sea,Biomes.WARM_OCEAN,15,false,"flying_fish");
            c.checkAtSea(sea,Biomes.COLD_OCEAN,13,false,"flying_fish");
            c.check(Biomes.DEEP_OCEAN,15,true,"wandering_albatross");
            c.check(Biomes.DEEP_OCEAN,4,false,"wandering_albatross");
            c.check(Biomes.DEEP_OCEAN,4,true,"marine_hatchetfish","oarfish","sailfish");
            c.check(Biomes.DEEP_OCEAN,5,true,"ocean_sunfish");
            c.check(Biomes.DEEP_OCEAN,15,false,"marine_hatchetfish","oarfish","sailfish","ocean_sunfish");
            c.check(Biomes.DEEP_OCEAN,0,false,"marine_hatchetfish","oarfish","sailfish","ocean_sunfish");
            c.check(Biomes.DEEP_OCEAN,0,true,"giant_isopod");
            c.check(Biomes.DEEP_OCEAN,1,false,"giant_isopod");
            c.check(Biomes.DEEP_OCEAN,15,false,"giant_isopod");
            c.put(0,Blocks.SEAGRASS.defaultBlockState());
            c.check(Biomes.DEEP_OCEAN,1,false,"giant_isopod");
            c.put(0,Blocks.GRAVEL.defaultBlockState());
            c.check(Biomes.DEEP_OCEAN,1,true,"giant_isopod");
            c.verify();
        }
        helper.succeed();
    }
}
