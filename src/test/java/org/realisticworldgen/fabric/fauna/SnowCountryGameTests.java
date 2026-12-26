package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Natural spawn checks and live winter animal behaviour on a real test floor. */
public class SnowCountryGameTests {
    private static ServerLevelAccessor in(GameTestHelper helper,ResourceKey<Biome> key) {
        var level=helper.getLevel();
        var holder=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(key);
        return (ServerLevelAccessor)Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->
                    method.getName().equals("getBiome")?holder:method.invoke(level,args));
    }

    private static void check(GameTestHelper helper,BlockPos pos,ResourceKey<Biome> biome,EntityType<?> type,boolean expect) {
        var level=in(helper,biome);
        for(var reason:new EntitySpawnReason[]{EntitySpawnReason.NATURAL,EntitySpawnReason.CHUNK_GENERATION}) {
            var rolls=VanillaWildlife.choices(level,pos,MobCategory.CREATURE,WeightedList.<SpawnerData>of(),
                    reason==EntitySpawnReason.CHUNK_GENERATION);
            var matches=rolls.unwrap().stream().filter(e->e.value().type()==type).toList();
            boolean inPool=matches.size()==1&&matches.getFirst().weight()==1;
            boolean placement=SpawnPlacements.isSpawnPositionOk(type,level,pos);
            boolean habitat=VanillaWildlife.rules(type,level,reason,pos,level.getRandom(),()->false);
            helper.assertTrue((inPool&&placement&&habitat)==expect,
                    reason+" "+type+" in "+biome+" pool="+inPool+" placement="+placement+" habitat="+habitat);
        }
    }

    // The normal GameTest barrier roof counts as a ceiling on the surface heightmap.
    @GameTest(skyAccess=true)
    public void naturalAndChunkRollsNeedNoCustomStock(GameTestHelper helper) {
        var pos=helper.absolutePos(new BlockPos(2,3,2));
        var level=helper.getLevel();
        var floor=level.getBlockState(pos.below());
        var feet=level.getBlockState(pos);
        try {
            level.setBlock(pos.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
            check(helper,pos,Biomes.TAIGA,StoatContent.TYPE,true);
            check(helper,pos,Biomes.SNOWY_PLAINS,StoatContent.TYPE,true);
            check(helper,pos,Biomes.SNOWY_PLAINS,FrostlingContent.TYPE,false);
            check(helper,pos,Biomes.DESERT,StoatContent.TYPE,false);
            check(helper,pos,Biomes.STONY_PEAKS,StoatContent.TYPE,false);
            level.setBlock(pos.below(),Blocks.PODZOL.defaultBlockState(),2);
            check(helper,pos,Biomes.OLD_GROWTH_SPRUCE_TAIGA,StoatContent.TYPE,true);
            level.setBlock(pos.below(),Blocks.SNOW_BLOCK.defaultBlockState(),2);
            level.setBlock(pos,Blocks.SNOW.defaultBlockState(),2);
            check(helper,pos,Biomes.SNOWY_TAIGA,StoatContent.TYPE,true);
            check(helper,pos,Biomes.FROZEN_PEAKS,FrostlingContent.TYPE,true);
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
            level.setBlock(pos.below(),Blocks.PACKED_ICE.defaultBlockState(),2);
            check(helper,pos,Biomes.FROZEN_OCEAN,FrostlingContent.TYPE,true);
            level.setBlock(pos.below(),Blocks.WATER.defaultBlockState(),2);
            check(helper,pos,Biomes.FROZEN_OCEAN,FrostlingContent.TYPE,false);
            check(helper,pos,Biomes.FROZEN_OCEAN,StoatContent.TYPE,false);
        } finally {
            level.setBlock(pos.below(),floor,2);
            level.setBlock(pos,feet,2);
        }
        helper.succeed();
    }

    @GameTest
    public void stockProbesUseOnlyLoadedSurfaceBiomes(GameTestHelper helper) {
        var pos=helper.absolutePos(new BlockPos(2,3,2));
        int x=pos.getX(),z=pos.getZ();
        helper.assertTrue(SnowCountry.stoatSurfaceBiome(in(helper,Biomes.SNOWY_TAIGA),x,z),"cold forest pocket");
        helper.assertFalse(SnowCountry.stoatSurfaceBiome(in(helper,Biomes.STONY_PEAKS),x,z),"warm bare rock");
        var unloaded=(ServerLevelAccessor)Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->{
                    if(method.getName().equals("hasChunksAt"))return false;
                    throw new AssertionError("Read from unloaded column: "+method.getName());
                });
        helper.assertFalse(SnowCountry.stoatSurfaceBiome(unloaded,x,z),"unloaded pocket");
        helper.succeed();
    }

    @GameTest
    public void aNameTagProtectsPrey(GameTestHelper helper) {
        var hare=EntityTypes.RABBIT.create(helper.getLevel(),EntitySpawnReason.NATURAL);
        helper.assertTrue(Stoat.prey(hare),"wild adult rabbit");
        hare.setCustomName(Component.literal("Snowdrop"));
        helper.assertFalse(Stoat.prey(hare),"named rabbit");
        helper.succeed();
    }

    private static final int WINTER_TICKS=480;

    @GameTest(maxTicks=WINTER_TICKS,skyAccess=true)
    public void winterWildlife(GameTestHelper helper) {
        helper.assertTrue(BuiltInRegistries.ITEM.getKey(StoatContent.EGG).getPath().equals("stoat_spawn_egg"),"missing stoat egg");
        helper.assertTrue(BuiltInRegistries.ITEM.getKey(FrostlingContent.EGG).getPath().equals("frostling_spawn_egg"),"missing frostling egg");
        var level=helper.getLevel();
        var center=helper.absolutePos(new BlockPos(3,2,3));
        var den=center.south();
        var stoat=StoatContent.TYPE.create(level,EntitySpawnReason.TRIGGERED);
        var frostling=FrostlingContent.TYPE.create(level,EntitySpawnReason.TRIGGERED);
        var rabbit=EntityTypes.RABBIT.create(level,EntitySpawnReason.TRIGGERED);
        rabbit.setNoAi(true);
        rabbit.setAge(0);
        rabbit.setPos(Vec3.atBottomCenterOf(center.north().east()));
        stoat.setPos(Vec3.atBottomCenterOf(center.north().west()));
        frostling.setPos(Vec3.atBottomCenterOf(den));
        helper.assertTrue(Stoat.prey(rabbit),"hunt needs a wild adult rabbit");

        var original=new LinkedHashMap<BlockPos,BlockState>();
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++) {
            var floor=center.offset(x,-1,z);
            original.put(floor,level.getBlockState(floor));
            level.setBlock(floor,Blocks.SNOW_BLOCK.defaultBlockState(),2);
        }
        // A foraging stoat can push the burrowing Frostling off its den after the hunt.
        // Keep the den open to the sky and clear for the hop. The hunt runs one row north
        // of the nearest wall, with its original sight line and pounce clearance.
        for(var direction:Direction.Plane.HORIZONTAL)for(int y=0;y<2;y++) {
            var wall=den.relative(direction).above(y);
            original.put(wall,level.getBlockState(wall));
            level.setBlock(wall,Blocks.GLASS.defaultBlockState(),2);
        }
        // A low overhang keeps the prey visible but delays the jump. Otherwise STALK and
        // POUNCE can happen in the same tick at this range.
        var overhang=center.north().above();
        original.put(overhang,level.getBlockState(overhang));
        level.setBlock(overhang,Blocks.STONE.defaultBlockState(),2);
        Runnable cleanup=()->{
            stoat.discard();
            frostling.discard();
            rabbit.discard();
            original.forEach((pos,state)->level.setBlock(pos,state,2));
        };
        if(!level.addFreshEntity(rabbit)||!level.addFreshEntity(stoat)||!level.addFreshEntity(frostling)) {
            cleanup.run();
            helper.fail("could not place winter wildlife");
            return;
        }
        // Let the first physics ticks establish ground contact before the animals start their goals.
        var hunt=EnumSet.noneOf(Stoat.Activity.class);
        var dive=EnumSet.noneOf(Frostling.Activity.class);
        var huntPhases=EnumSet.allOf(Stoat.Activity.class);
        var divePhases=EnumSet.allOf(Frostling.Activity.class);
        helper.onEachTick(()->{
            if(hunt.add(stoat.activity())&&stoat.activity()==Stoat.Activity.STALK)
                level.setBlock(overhang,original.get(overhang),2);
            dive.add(frostling.activity());
            boolean hunted=hunt.containsAll(huntPhases)&&stoat.activity()==Stoat.Activity.FORAGE;
            boolean surfaced=dive.containsAll(divePhases)&&frostling.activity()==Frostling.Activity.WANDER;
            if(!(hunted&&surfaced)&&helper.getTick()<WINTER_TICKS-1)return;
            try {
                helper.assertTrue(hunted,"incomplete hunt "+hunt+", now "+stoat.activity());
                helper.assertTrue(surfaced,"incomplete dive "+dive+", now "+frostling.activity());
                helper.assertTrue(frostling.blockPosition().equals(den),"Frostling left its original den");
                helper.assertTrue(level.getBlockState(den.below()).is(Blocks.SNOW_BLOCK),"burrowing destroyed the snow");
            } finally {
                cleanup.run();
            }
            helper.succeed();
        });
    }
}
