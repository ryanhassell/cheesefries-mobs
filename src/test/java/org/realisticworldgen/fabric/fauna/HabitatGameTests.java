package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.Difficulty;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.PowderSnowLayerBlock;
import org.realisticworldgen.fabric.SnowloggedVegetationBlock;
import org.realisticworldgen.fabric.WorldgenContent;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The stock test world is flat. Substitute one representative column at a
 * time so that a deep-water entry cannot pass on a dry summit, or vice versa. */
public class HabitatGameTests {
    private static final WeightedList<SpawnerData> EMPTY=WeightedList.of();

    /** MB-102. A swimmer already against the bar has to lift its belly, not just expose its eyes. */
    @GameTest
    public void crocodileHaulsOutAndAbandonsFloodedGravel(GameTestHelper helper) {
        var level=helper.getLevel();
        var bank=helper.absolutePos(new BlockPos(3,34,3));
        var floor=bank.offset(-3,-3,-2);
        var top=bank.offset(2,-1,2);
        for(var p:BlockPos.betweenClosed(floor,top)) helper.assertTrue(level.getBlockState(p).isAir(),"empty test volume");
        helper.assertTrue(level.getBlockState(bank).isAir()&&level.canSeeSky(bank),"clear bank");
        var time=level.getDefaultClockTime();
        var adult=CrocodileContent.CROCODILE.create(level,EntitySpawnReason.COMMAND);
        var goal=adult.goal(CrocodileBankGoal.class);
        try {
            helper.setTime(3000);
            for(var p:BlockPos.betweenClosed(floor,top)) {
                boolean pool=p.getY()>floor.getY()&&p.getX()>floor.getX()&&p.getX()<bank.getX()
                        &&Math.abs(p.getZ()-bank.getZ())<2;
                var block=pool?Blocks.WATER:p.equals(bank.below())?Blocks.GRAVEL:Blocks.DIRT;
                level.setBlock(p,block.defaultBlockState(),18);
            }
            // Step the installed goal and real travel in one server turn, with no teleport to the target.
            adult.getGoalSelector().removeAllGoals(g->g!=goal);
            adult.snapTo(bank.getX()-.73,bank.getY()-.39,bank.getZ()+.5,-90,0);
            adult.setOnGround(false);
            adult.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            for(int i=0;i<60&&goal.lyingTicks()<4;i++) {
                adult.tickCount++;
                adult.baseTick();
                if(i==0) {
                    helper.assertTrue(adult.isInWater(),"starts swimming");
                    adult.getRandom().setSeed(0);
                }
                adult.aiStep();
                if(i==0) helper.assertTrue(bank.equals(goal.spot()),"chose the open gravel");
            }
            helper.assertTrue(goal.lying()&&adult.work()==Crocodile.Work.BASK&&adult.onGround()
                    &&!adult.isInWater()&&adult.getY()>=bank.getY()-.001,"must climb onto dry gravel before resting");
            level.setBlock(bank,Blocks.WATER.defaultBlockState(),18);
            for(int i=0;i<20&&goal.lying();i++) goal.tick();
            helper.assertFalse(goal.lying(),"rising water ends basking");
        } finally {
            goal.stop();
            adult.discard();
            level.setBlock(bank,Blocks.AIR.defaultBlockState(),18);
            for(var p:BlockPos.betweenClosed(floor,top)) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
            helper.setTime(time);
        }
        helper.succeed();
    }

    @GameTest
    public void greySealFloeRequiresOpenSwimmingWater(GameTestHelper helper) {
        // Normal 847 frozen ocean. The landing is one cell east of open water.
        var feet=new BlockPos(-1591,63,897);
        var edge=feet.west();
        var cells=new HashMap<BlockPos,Block>();
        var missing=new HashSet<BlockPos>();
        var border=helper.getLevel().getWorldBorder();
        var view=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                    case "getWorldBorder" -> border;
                    case "getSeaLevel" -> 63;
                    case "hasChunkAt" -> !missing.contains(args[0]);
                    case "getBlockState" -> {
                        var p=(BlockPos)args[0];
                        if(missing.contains(p))throw new AssertionError("unloaded seal exit "+p);
                        yield cells.getOrDefault(p,Blocks.AIR).defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
        java.util.function.BooleanSupplier canLand=()->SpawnPlacements.isSpawnPositionOk(GreySealContent.GREY_SEAL,view,feet);
        cells.put(feet.below(),Blocks.ICE);
        cells.put(feet.below(2),Blocks.WATER);
        cells.put(edge.below(),Blocks.WATER);
        helper.assertFalse(canLand.getAsBoolean(),"shallow opening");
        cells.put(edge.below(2),Blocks.WATER);
        helper.assertTrue(canLand.getAsBoolean(),"grey seal at open floe edge");
        missing.add(edge);
        missing.add(edge.below());
        helper.assertFalse(canLand.getAsBoolean(),"unloaded opening");
        missing.clear();
        cells.put(edge,Blocks.STONE);
        helper.assertFalse(canLand.getAsBoolean(),"blocked slide");
        cells.remove(edge);
        cells.put(feet.below(2),Blocks.AIR);
        helper.assertFalse(canLand.getAsBoolean(),"unsupported lid");
        cells.put(feet.below(2),Blocks.WATER);
        cells.put(feet.below(),Blocks.BRITTLE_ICE);
        helper.assertFalse(canLand.getAsBoolean(),"fragile ice");
        cells.put(feet.below(),Blocks.GRAVEL);
        helper.assertTrue(canLand.getAsBoolean(),"ordinary shore");
        helper.succeed();
    }

    @GameTest
    public void dependentSpawnsCheckTheirOwnFootprint(GameTestHelper helper) {
        var level=helper.getLevel();
        var parent=LynxContent.LYNX.create(level,EntitySpawnReason.NATURAL);
        var kitten=LynxContent.LYNX.create(level,EntitySpawnReason.BREEDING);
        var cow=ManateeContent.MANATEE.create(level,EntitySpawnReason.NATURAL);
        var calf=ManateeContent.MANATEE.create(level,EntitySpawnReason.NATURAL);
        kitten.setBaby(true);
        calf.setBaby(true);
        var origin=new BlockPos(-1,64,-1);
        var start=net.minecraft.world.phys.Vec3.atBottomCenterOf(origin);
        var corner=origin.east().south();
        var blocks=new HashMap<BlockPos,Block>();
        var missing=new HashSet<BlockPos>();
        var view=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                    case "getWorldBorder" -> level.getWorldBorder();
                    case "hasChunkAt" -> !missing.contains(args[0]);
                    case "getBlockState" -> {
                        var p=(BlockPos)args[0];
                        if(missing.contains(p))throw new AssertionError("unloaded young site "+p);
                        yield blocks.getOrDefault(p,p.getY()==63?Blocks.PODZOL:Blocks.AIR).defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
        parent.snapTo(start);
        var preferred=start.add(.6,0,.6);
        kitten.snapTo(preferred);
        helper.assertTrue(YoungSite.place(view,EntitySpawnReason.NATURAL,parent,kitten,false)
                &&kitten.position().equals(preferred),"keep a clear natural offset");
        // NaturalSpawner clamps a generation roll on the minimum corner by the mother's width.
        var min=new BlockPos(-16,64,-16);
        var width=parent.getBbWidth();
        parent.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(min).add(width-.5,0,width-.5));
        kitten.snapTo(parent.position().add(.6,0,.6));
        blocks.put(min.east().south(),Blocks.STONE);
        helper.assertTrue(YoungSite.place(view,EntitySpawnReason.CHUNK_GENERATION,parent,kitten,false)
                &&parent.chunkPosition().equals(kitten.chunkPosition())
                &&!kitten.blockPosition().equals(min.east().south()),"stay clear inside generating chunk");
        parent.snapTo(start);
        kitten.snapTo(preferred);
        blocks.put(corner,Blocks.STONE);
        helper.assertTrue(YoungSite.place(view,EntitySpawnReason.NATURAL,parent,kitten,false)
                &&!kitten.blockPosition().equals(corner),"wall beside mother");
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL)blocks.put(origin.relative(side).below(),Blocks.AIR);
        kitten.snapTo(preferred);
        helper.assertFalse(YoungSite.place(view,EntitySpawnReason.NATURAL,parent,kitten,false),"no ledge");
        cow.snapTo(start);
        calf.snapTo(start.add(.7,0,.4));
        blocks.clear();
        blocks.put(origin,Blocks.WATER);
        helper.assertFalse(YoungSite.place(view,EntitySpawnReason.NATURAL,cow,calf,true),"dry bank");
        blocks.put(origin.east(),Blocks.WATER);
        blocks.put(origin.south(),Blocks.WATER);
        missing.add(corner);
        helper.assertTrue(YoungSite.place(view,EntitySpawnReason.NATURAL,cow,calf,true)
                &&!calf.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(corner)),
                "whole calf stays in loaded water");
        helper.succeed();
    }

    @GameTest
    public void youngAvoidFreezingPowder(GameTestHelper helper) {
        var level=helper.getLevel();
        var kitten=LynxContent.LYNX.create(level,EntitySpawnReason.BREEDING);
        kitten.setBaby(true);
        var site=new YoungSite(level,null,kitten.getType(),kitten.getDimensions(kitten.getPose()),false);
        var pos=helper.absolutePos(new BlockPos(1,2,1));
        var feet=net.minecraft.world.phys.Vec3.atBottomCenterOf(pos);
        var before=level.getBlockState(pos);
        var floor=level.getBlockState(pos.below());
        var powder=WorldgenContent.POWDER_SNOW_LAYER.defaultBlockState();
        var grass=WorldgenContent.SNOWLOGGED_VEGETATION.defaultBlockState()
                .setValue(SnowloggedVegetationBlock.KIND,SnowloggedVegetationBlock.Kind.POWDER);
        try {
            level.setBlock(pos.below(),Blocks.GRASS_BLOCK.defaultBlockState(),18);
            for(int n:new int[]{4,5,8}) {
                for(var drift:List.of(powder.setValue(PowderSnowLayerBlock.LAYERS,n),
                        grass.setValue(SnowloggedVegetationBlock.LAYERS,n))) {
                    level.setBlock(pos,drift,18);
                    helper.assertTrue(level.getBlockState(pos)==drift&&site.fits(feet)==(n<=4),
                            "kitten at ground level in "+drift);
                }
            }
        } finally {
            level.setBlock(pos,before,18);
            level.setBlock(pos.below(),floor,18);
        }
        helper.succeed();
    }

    @GameTest
    public void naturalAndExtraGroupsHaveSeparateCeilings(GameTestHelper helper) {
        for(String id:List.of("garden_snail","ice_worm","minnow","bat_colony")) {
            var type=animal(id);
            var body=type.create(helper.getLevel(),EntitySpawnReason.NATURAL);
            helper.assertTrue(body instanceof SmallFauna,id+" has no stock marker");
            var category=VanillaWildlife.category(type);
            helper.assertTrue(category!=MobCategory.MISC&&VanillaWildlife.recount(body,true)==category,
                    id+" uncharged natural resident");
            SmallFaunaStock.prepare(body,0,0,0,0);
            helper.assertTrue(VanillaWildlife.recount(body,true)==MobCategory.MISC,id+" double counted stock");
            helper.assertTrue(VanillaWildlife.recount(body,false)==category,id+" missing default count");
        }
        helper.succeed();
    }

    @GameTest
    public void residentTablesUseTheSameCappedSpeciesWithOrWithoutPlanetStock(GameTestHelper helper) {
        for(var entry:BiomeResidents.BIOMES.entrySet()) {
            String biome=entry.getKey();
            var expected=entry.getValue().species();
            for(boolean planet:new boolean[]{false,true}) {
                var found=new HashSet<String>();
                for(var category:MobCategory.values()) {
                    var rows=VanillaWildlife.biomeChoices(biome,category,EMPTY,false,planet);
                    for(var weighted:rows.unwrap()) {
                        var type=weighted.value().type();
                        var key=BuiltInRegistries.ENTITY_TYPE.getKey(type);
                        helper.assertTrue(key.getNamespace().equals("realistic_worldgen"),"substitution "+biome+" "+key);
                        helper.assertTrue(category!=MobCategory.MISC&&category==VanillaWildlife.category(type),"uncapped "+key);
                        helper.assertTrue(type.canSummon()||VanillaWildlife.light(type),"unspawnable "+key);
                        helper.assertTrue(weighted.weight()==1&&weighted.value().count().maxInclusive()<=4,"weight or pack "+key);
                        helper.assertTrue(found.add(key.getPath()),"duplicate "+key+" in "+biome);
                    }
                    helper.assertTrue(rows==VanillaWildlife.biomeChoices(biome,category,rows,false,planet),
                            "pre-existing row duplicated in "+biome);
                }
                helper.assertTrue(planet?found.equals(expected):found.containsAll(expected),biome+" "+found);
            }
        }
        helper.succeed();
    }

    @GameTest
    public void generatedWalrusRechecksTheClampedLanding(GameTestHelper helper) {
        var type=animal("walrus");
        var sampled=new BlockPos(-16,63,6);
        var feet=BlockPos.containing(sampled.getX()+type.getWidth(),63,6);
        helper.assertTrue(feet.equals(sampled.east()),"width crosses the first column");
        var base=ICE.view(helper.getLevel(),feet,"frozen_ocean");
        var cells=new HashMap<BlockPos,Block>();
        cells.put(sampled.below(),Blocks.ICE);
        cells.put(sampled.below(2),Blocks.WATER);
        var view=(ServerLevelAccessor)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->{
                    if(method.getName().equals("getBlockState")&&cells.containsKey(args[0]))
                        return cells.get(args[0]).defaultBlockState();
                    return method.invoke(base,args);
                });
        helper.assertTrue(SpawnPlacements.isSpawnPositionOk(type,view,sampled),"original safe sea ice");
        var reason=EntitySpawnReason.CHUNK_GENERATION;
        var random=view.getRandom();
        java.util.function.BooleanSupplier accepts=()->VanillaWildlife.rules(type,view,reason,feet,random,
                ()->SpawnPlacements.checkSpawnRules(type,view,reason,feet,random));
        cells.put(feet.below(),Blocks.BRITTLE_ICE);
        cells.put(feet.below(2),Blocks.AIR);
        helper.assertFalse(accepts.getAsBoolean(),"clamped onto brittle ice");
        cells.put(feet.below(),Blocks.ICE);
        helper.assertFalse(accepts.getAsBoolean(),"clamped onto unsupported ice");
        cells.put(feet.below(2),Blocks.WATER);
        helper.assertTrue(accepts.getAsBoolean(),"supported floe");
        cells.put(feet.below(),Blocks.GRAVEL);
        helper.assertTrue(accepts.getAsBoolean(),"ordinary shore");
        helper.succeed();
    }

    @GameTest
    public void generatedWideLandAnimalsRecheckGroundAfterClamping(GameTestHelper helper) {
        var sampled=new BlockPos(-16,63,9);
        var reason=EntitySpawnReason.CHUNK_GENERATION;
        for(String id:List.of("musk_ox","moose","yak","crocodile","wildebeest")) {
            var type=animal(id);
            String biome=switch(id) {
                case "musk_ox" -> "snowy_plains";
                case "moose" -> "snowy_taiga";
                case "yak" -> "snowy_slopes";
                case "crocodile" -> "river";
                default -> "savanna";
            };
            var feet=BlockPos.containing(sampled.getX()+type.getWidth(),63,9);
            helper.assertTrue(feet.equals(sampled.east()),id+" shifts to the second column");
            var safe=biome.startsWith("snowy")?Blocks.SNOW_BLOCK:Blocks.GRASS_BLOCK;
            var start=new Site(safe,0,false).view(helper.getLevel(),sampled,biome);
            helper.assertTrue(SpawnPlacements.isSpawnPositionOk(type,start,sampled),id+" valid initial ground");
            for(var floor:List.of(safe,Blocks.BRITTLE_ICE,Blocks.ICE,Blocks.MAGMA_BLOCK)) {
                var view=new Site(floor,0,false).view(helper.getLevel(),feet,biome);
                var rng=view.getRandom();
                boolean expected=floor==safe;
                helper.assertTrue(SpawnPlacements.isSpawnPositionOk(type,view,feet)==expected,id+" registered "+floor);
                helper.assertTrue(VanillaWildlife.rules(type,view,reason,feet,rng,
                        ()->SpawnPlacements.checkSpawnRules(type,view,reason,feet,rng))==expected,id+" landing "+floor);
            }
        }
        helper.succeed();
    }

    @GameTest
    public void initialPlanetCreaturesUseTheSurfaceBiome(GameTestHelper helper) {
        var level=helper.getLevel();
        var sky=new BlockPos(-32,level.getMaxY(),16);
        var surface=new BlockPos(-24,96,24);
        var plains=GRASS.view(level,sky,"plains").getBiome(sky);
        var volcano=BASALT.view(level,surface,"volcano").getBiome(surface);
        int[] reads={0};
        var region=(ServerLevelAccessor)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                    case "getHeight" -> {
                        helper.assertTrue(args[0]==Heightmap.Types.MOTION_BLOCKING_NO_LEAVES
                                &&args[1].equals(surface.getX())&&args[2].equals(surface.getZ()),"wrong surface column");
                        reads[0]++;
                        yield surface.getY();
                    }
                    case "getBiome" -> surface.equals(args[0])?volcano:plains;
                    default -> throw new AssertionError(method.getName());
                });
        var base=WeightedList.<SpawnerData>builder().add(new SpawnerData(net.minecraft.world.entity.EntityTypes.COW,ConstantInt.of(1)),7).build();
        var category=MobCategory.CREATURE;
        var generated=VanillaWildlife.biomeChoices(region,sky,category,base,true,true);
        helper.assertTrue(generated.unwrap().getFirst().equals(base.unwrap().getFirst()),"base spawn changed");
        helper.assertTrue(VanillaWildlife.contains(generated,animal("rock_hyrax"))
                &&!VanillaWildlife.contains(generated,animal("bison")),"initial pack used the sky biome");
        var runtime=VanillaWildlife.biomeChoices(region,sky,category,base,false,true);
        var ordinary=VanillaWildlife.biomeChoices(region,sky,category,base,true,false);
        helper.assertTrue(VanillaWildlife.contains(runtime,animal("bison"))
                &&VanillaWildlife.contains(ordinary,animal("bison")),"sampled biome lost");
        helper.assertTrue(reads[0]==1,"unexpected heightmap lookups");
        helper.succeed();
    }

    @GameTest
    public void hangingMammalsNeedAnOpenDrop(GameTestHelper helper) {
        var level=helper.getLevel();
        var bed=helper.absolutePos(new BlockPos(2,2,2));
        var low=new Site(Blocks.GRASS_BLOCK,0,Feature.LOW_CANOPY).view(level,bed,"bamboo_jungle");
        var open=CANOPY.view(level,bed,"bamboo_jungle");
        for(String id:List.of("malayan_colugo","three_toed_sloth","spectacled_flying_fox")) {
            var type=animal(id);
            helper.assertFalse(allowed(low,bed,type),id+" on the ground under low foliage");
            helper.assertTrue(allowed(open,bed.above(),type),id+" under a branch with air below");
        }
        helper.succeed();
    }

    private enum Feature { PLAIN, CANOPY, LOW_CANOPY, SEAGRASS, SHORE, LEDGE, SHELF_STEP }

    private record Site(Block floor,int water,boolean cave,int headroom,Block lowerWater,Feature feature) {
        Site(Block floor,int water,boolean cave,int headroom,Block lowerWater) {
            this(floor,water,cave,headroom,lowerWater,Feature.PLAIN);
        }
        Site(Block floor,int water,boolean cave) {this(floor,water,cave,5,Blocks.WATER);}
        Site(Block floor,int water,Feature feature) {this(floor,water,false,5,Blocks.WATER,feature);}

        int lastPosition() {return water+(cave?4:feature==Feature.CANOPY?1:0);}

        Block block(BlockPos pos,BlockPos bed) {
            int y=pos.getY()-bed.getY();
            if(feature==Feature.SHELF_STEP&&y==0&&(pos.equals(bed.south())||pos.equals(bed.south().west())))
                return floor;
            if(feature==Feature.CANOPY&&y==2)return Blocks.OAK_LOG;
            if(feature==Feature.LOW_CANOPY&&y==1)return Blocks.OAK_LEAVES;
            if(feature==Feature.SEAGRASS&&y==0&&pos.equals(bed.east()))return Blocks.SEAGRASS;
            if(feature==Feature.SHORE&&pos.equals(bed.below().east()))return Blocks.WATER;
            if(feature==Feature.LEDGE&&pos.getX()==bed.getX()+((bed.getX()&15)<8?2:-2)&&y<3)return Blocks.STONE;
            if(y<0)return floor;
            if(y<water)return y<6?lowerWater:Blocks.WATER;
            if(cave&&y>=water+headroom)return Blocks.STONE;
            return Blocks.AIR;
        }

        ServerLevelAccessor view(ServerLevel level,BlockPos bed,String path) {
            var row=BiomeResidents.BIOMES.get(path);
            var key=ResourceKey.create(Registries.BIOME,Identifier.fromNamespaceAndPath(
                    row!=null?row.namespace():"minecraft",path));
            var holder=Holder.Reference.createStandAlone(new HolderOwner<Biome>(){},key);
            return (ServerLevelAccessor)Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                        case "getBiome" -> holder;
                        case "getSeaLevel" -> bed.getY()+water;
                        case "getHeight" -> bed.getY()+water+(cave?headroom+1:0);
                        case "getDifficulty" -> Difficulty.NORMAL;
                        case "hasChunksAt","hasChunkAt" -> true;
                        // Monster.isDarkEnoughToSpawn reads the local value, including
                        // the overload with a custom sky reduction during storms.
                        case "getRawBrightness","getMaxLocalRawBrightness" -> cave?0:15;
                        case "getBrightness" -> cave||args[0]==LightLayer.BLOCK?0:15;
                        case "canSeeSky" -> !cave&&feature!=Feature.CANOPY&&feature!=Feature.LOW_CANOPY&&((BlockPos)args[0]).getY()>=bed.getY()+water;
                        case "getBlockState","getFluidState","isWaterAt","isEmptyBlock" -> {
                            var state=block((BlockPos)args[0],bed).defaultBlockState();
                            yield switch(method.getName()) {
                                case "getFluidState" -> state.getFluidState();
                                case "isWaterAt" -> state.is(Blocks.WATER);
                                case "isEmptyBlock" -> state.isAir();
                                default -> state;
                            };
                        }
                        default -> method.invoke(level,args);
                    });
        }
    }

    private static final Site GRASS=new Site(Blocks.GRASS_BLOCK,0,false), ROCK=new Site(Blocks.STONE,0,false),
            SAND=new Site(Blocks.SAND,0,false), ICE=new Site(Blocks.PACKED_ICE,0,false),
            SNOW=new Site(Blocks.SNOW_BLOCK,0,false), BASALT=new Site(Blocks.BASALT,0,false),
            POOL=new Site(Blocks.GRAVEL,4,false), BAY=new Site(Blocks.SAND,6,false),
            DEEP=new Site(Blocks.STONE,40,false), CAVE=new Site(Blocks.STONE,0,true),
            CAVE_LAKE=new Site(Blocks.STONE,4,true), LAVA_TUBE=new Site(Blocks.BASALT,0,true),
            CANOPY=new Site(Blocks.GRASS_BLOCK,0,Feature.CANOPY), PASTURE=new Site(Blocks.MUD,4,Feature.SEAGRASS),
            SHORE=new Site(Blocks.SAND,0,Feature.SHORE), SHALLOW=new Site(Blocks.MUD,2,false),
            LEDGE=new Site(Blocks.STONE,40,Feature.LEDGE),
            ICE_CAVE=new Site(Blocks.PACKED_ICE,0,true);

    private static List<Site> sites(String biome) {
        return switch(biome) {
            case "ice_caves" -> List.of(ICE_CAVE,CAVE);
            case "mercury_caves","crystal_caves","salt_caves" -> List.of(CAVE);
            case "sulfur_caves","lava_tubes","volcanic_depths" -> List.of(LAVA_TUBE,CAVE_LAKE);
            case "dripstone_caves","lush_caves","deep_dark","luminescent_caves","anchialine_cave",
                 "subterranean_delta","subterranean_river","cascade_gorge","deep_cave_lake","glowworm_lake"
                    -> List.of(CAVE,CAVE_LAKE);
            case "bamboo_jungle","tower_karst","stone_forest" -> List.of(CANOPY,GRASS,ROCK);
            case "tiankeng" -> List.of(CAVE,GRASS);
            case "hydrothermal_vents" -> List.of(LEDGE,DEEP);
            case "brine_pool","deep_ocean","deep_cold_ocean","deep_lukewarm_ocean"
                    -> List.of(DEEP);
            case "ocean","lukewarm_ocean","warm_ocean","cold_ocean","blue_hole","kelp_forest" -> List.of(BAY,DEEP);
            case "bioluminescent_bay" -> List.of(BAY);
            case "frozen_ocean","deep_frozen_ocean" -> List.of(ICE,SNOW,DEEP);
            case "frozen_river","bubble_lakes","glacial_flour_lakes" -> List.of(ICE,SNOW,POOL);
            case "inland_delta" -> List.of(SHALLOW,POOL,GRASS);
            case "mangrove_swamp" -> List.of(PASTURE,POOL,GRASS);
            case "river","swamp","drowned_tower_karst","peat_bog",
                 "prairie_potholes","oasis","hot_springs","travertine_terraces" -> List.of(POOL,GRASS);
            case "beach" -> List.of(POOL,SHORE,SAND);
            case "stony_shore","natron_lakes","soda_lakes","sabkha","salar" -> List.of(BAY,SAND,ROCK);
            case "volcano","caldera" -> List.of(BASALT,LAVA_TUBE);
            case "crater_lake","malpais","obsidian_flow","sulfur_flats" -> List.of(BASALT);
            case "thermokarst" -> List.of(ICE,SNOW,POOL);
            case "dry_valleys" -> List.of(ICE,ROCK);
            case "glacier","ice_shelf","snowy_beach","grove","snowy_plains","snowy_slopes","ice_spikes",
                 "frozen_peaks","snowy_taiga","patterned_ground" -> List.of(ICE,SNOW);
            case "mushroom_fields" -> List.of(new Site(Blocks.MYCELIUM,0,false));
            case "desert","hyperarid_desert","salt_flats","gypsum_dunes","yardangs" -> List.of(SAND);
            default -> List.of(GRASS,ROCK);
        };
    }

    private static boolean allowed(ServerLevelAccessor level,BlockPos pos,EntityType<?> type) {
        if(!SpawnPlacements.isSpawnPositionOk(type,level,pos))return false;
        var random=level.getRandom();
        var reason=EntitySpawnReason.NATURAL;
        if(!VanillaWildlife.rules(type,level,reason,pos,random,
                ()->SpawnPlacements.checkSpawnRules(type,level,reason,pos,random)))return false;
        var box=type.getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        for(var cell:BlockPos.betweenClosed(box.deflate(1.0E-7)))
            if(!level.getBlockState(cell).getCollisionShape(level,cell).isEmpty())return false;
        return true;
    }

    private static EntityType<?> animal(String id) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",id)).orElseThrow();
    }

    @GameTest
    public void netherAndEndWildlifeUseNativeFloorsAndVanillaCaps(GameTestHelper helper) {
        var at=new BlockPos(16,64,16);
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        for(var dimension:List.of(Level.NETHER,Level.END)) {
            boolean nether=dimension==Level.NETHER;
            var server=helper.getLevel().getServer().getLevel(dimension);
            var registry=server.registryAccess().lookupOrThrow(Registries.BIOME);
            var habitats=nether?DimensionWildlife.NETHER:DimensionWildlife.END;
            for(var entry:habitats.entrySet()) {
                String biome=entry.getKey();
                var key=ResourceKey.create(Registries.BIOME,Identifier.withDefaultNamespace(biome));
                var settings=registry.getOrThrow(key).value().getAttributes().applyModifier(spawns,spawns.defaultValue());
                var floor=switch(biome) {
                    case "soul_sand_valley" -> Blocks.SOUL_SOIL;
                    case "basalt_deltas" -> Blocks.BASALT;
                    case "warped_forest" -> Blocks.WARPED_NYLIUM;
                    case "crimson_forest" -> Blocks.CRIMSON_NYLIUM;
                    default -> nether?Blocks.NETHERRACK:Blocks.END_STONE;
                };
                var view=new Site(floor,0,nether).view(server,at,biome);
                var found=new HashSet<String>();
                for(var category:MobCategory.values()) {
                    var base=settings.getMobsToSpawn(category);
                    var rows=VanillaWildlife.choices(view,at,category,base,false);
                    if(category!=MobCategory.AMBIENT)helper.assertTrue(rows==base,"changed "+category+" in "+biome);
                    helper.assertTrue(rows.unwrap().subList(0,base.unwrap().size()).equals(base.unwrap()),"native weights "+biome);
                    helper.assertTrue(rows==VanillaWildlife.choices(view,at,category,rows,false),"duplicate "+biome);
                    helper.assertTrue(base==VanillaWildlife.choices(view,at,category,base,true),"chunk stock "+biome);
                    for(var weighted:rows.unwrap()) {
                        var type=weighted.value().type();
                        if(!VanillaWildlife.managed(type))continue;
                        String id=BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
                        helper.assertTrue(OuterFaunaContent.ids().contains(id),"Overworld species "+id+" in "+biome);
                        helper.assertTrue(category==MobCategory.AMBIENT&&type.getCategory()==category,"wrong cap "+id);
                        helper.assertTrue(type.canSummon()&&(!nether||type.fireImmune()),"unsafe "+id);
                        helper.assertTrue(weighted.weight()==1&&weighted.value().count().maxInclusive()==1,"pack "+id);
                        helper.assertTrue(allowed(view,at,type),"ineligible on "+floor+" in "+biome+" "+id);
                        helper.assertTrue(found.add(id),"duplicate "+id+" in "+biome);
                    }
                }
                helper.assertTrue(found.equals(entry.getValue().species()),biome+" "+found);
            }
        }
        helper.succeed();
    }

    @GameTest
    public void dimensionBoundariesAndHeadroomAreEnforced(GameTestHelper helper) {
        var at=new BlockPos(16,64,16);
        var overworld=helper.getLevel();
        var nether=overworld.getServer().getLevel(Level.NETHER);
        var end=overworld.getServer().getLevel(Level.END);
        var ash=new Site(Blocks.NETHERRACK,0,true).view(nether,at,"nether_wastes");
        var island=new Site(Blocks.END_STONE,0,false).view(end,at,"the_end");
        for(String id:List.of("cave_cricket","lava_lizard","embered","smoldered")) {
            helper.assertFalse(allowed(ash,at,animal(id)),id+" in Nether");
            helper.assertFalse(allowed(island,at,animal(id)),id+" in End");
        }
        var roof=new Site(Blocks.BEDROCK,0,false).view(nether,at,"nether_wastes");
        var stone=ROCK.view(end,at,"the_end");
        for(var species:OuterFaunaContent.Species.values()) {
            var type=animal(species.path);
            helper.assertTrue(VanillaWildlife.managed(type),"unmanaged "+species.path);
            helper.assertFalse(allowed(species.nether?island:ash,at,type),"crossed dimensions "+species.path);
            helper.assertFalse(allowed(species.nether?roof:stone,at,type),"foreign floor "+species.path);
            var site=new Site(species.nether?Blocks.NETHERRACK:Blocks.END_STONE,0,true,1,Blocks.WATER);
            String biome=species.nether?"nether_wastes":"the_end";
            var low=site.view(species.nether?nether:end,at,biome);
            helper.assertTrue(SpawnPlacements.checkSpawnRules(type,low,EntitySpawnReason.NATURAL,at,low.getRandom())
                    ==(!species.flying && type.getHeight() <= 1),"one cell headroom "+species.path);
            var twoHigh=new Site(site.floor,0,true,2,Blocks.OBSIDIAN).view(species.nether?nether:end,at,biome);
            helper.assertTrue(SpawnPlacements.checkSpawnRules(type,twoHigh,EntitySpawnReason.NATURAL,at,twoHigh.getRandom())
                    ==(species!=OuterFaunaContent.Species.BASALT_SENTINEL),"two cell headroom "+species.path);
            var wrong=new Site(site.floor,0,true).view(overworld,at,biome);
            helper.assertFalse(SpawnPlacements.checkSpawnRules(type,wrong,EntitySpawnReason.NATURAL,at,wrong.getRandom()),
                    "Overworld "+species.path);
        }
        helper.succeed();
    }

    @GameTest
    public void colugoBrowsesOnlyOnBarkUnderLeavesAfterDark(GameTestHelper helper) {
        var level=helper.getLevel();
        var grip=helper.absolutePos(new BlockPos(3,3,3));
        var leaf=Blocks.JUNGLE_LEAVES.defaultBlockState();
        helper.assertTrue(level.isEmptyBlock(grip)&&level.isEmptyBlock(grip.east())
                &&level.isEmptyBlock(grip.above()),"clear test perch");
        long clock=level.getDefaultClockTime();
        try {
            level.setBlock(grip.east(),Blocks.JUNGLE_LOG.defaultBlockState(),18);
            level.setBlock(grip.above(),leaf,18);
            for(int hour:new int[]{6000,18000}) {
                helper.setTime(hour);
                level.environmentAttributes().invalidateTickCache();
                level.updateSkyBrightness();
                var animal=ColugoContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                animal.snapTo(grip.getX()+.72,grip.getY(),grip.getZ()+.5,0,0);
                for(int tick=1;tick<=32;tick++) {
                    animal.tickCount=tick;
                    animal.moveThroughTrees(level);
                    boolean browse=hour==18000&&tick>=5&&tick<=24;
                    helper.assertTrue(animal.posture()==(browse?Colugo.BROWSE:Colugo.CLING),"bark pose at "+hour+" tick "+tick);
                }
                helper.assertTrue(level.getBlockState(grip.above())==leaf,"leaves remain in place");
            }
        } finally {
            helper.setTime(clock);
            level.environmentAttributes().invalidateTickCache();
            level.updateSkyBrightness();
            level.setBlock(grip.above(),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(grip.east(),Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    @GameTest
    public void everyListedSpeciesPassesPlacementInItsHabitat(GameTestHelper helper) {
        var level=helper.getLevel();
        var bed=helper.absolutePos(new BlockPos(3,3,3));
        long time=level.getDefaultClockTime();
        var passed=new HashMap<String,Set<String>>();
        try {
            for(int hour:new int[]{6000,18000}) {
                helper.setTime(hour);
                // The two readings happen within one server tick. Refresh the cached sky
                // between them, just as the level does at the start of the next tick.
                level.environmentAttributes().invalidateTickCache();
                level.updateSkyBrightness();
                helper.assertTrue(level.isDarkOutside()==(hour==18000),"stale daylight at "+hour);
                for(var entry:BiomeResidents.BIOMES.entrySet()) {
                    var biome=entry.getKey();
                    var found=passed.computeIfAbsent(biome,k->new HashSet<>());
                    for(var site:sites(biome)) {
                        var view=site.view(level,bed,biome);
                        for(String id:entry.getValue().species()) {
                            if(found.contains(id))continue;
                            var type=animal(id);
                            for(int y=0;y<=site.lastPosition();y++) {
                                if(allowed(view,bed.above(y),type)) {
                                    found.add(id);
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            helper.setTime(time);
            level.environmentAttributes().invalidateTickCache();
            level.updateSkyBrightness();
        }
        var gaps=new ArrayList<String>();
        passed.forEach((biome,found)->{
            var missing=new java.util.TreeSet<>(BiomeResidents.BIOMES.get(biome).species());
            missing.removeAll(found);
            if(found.size()<5||!missing.isEmpty())gaps.add(biome+" found "+found.size()+", missing "+missing);
        });
        helper.assertTrue(gaps.isEmpty(),"Resident placement gaps "+gaps);
        System.out.println("Placement probes passed for "+passed.size()+" Overworld biomes, "
                +passed.values().stream().mapToInt(Set::size).sum()+" eligible resident pairs");
        helper.succeed();
    }

    // Fixed witnesses, independent of habitats.json. The general coverage loop above can
    // lose a resident silently if it disappears from the list, or pass on another floor.
    @GameTest
    public void polarResidentsKeepTheirOwnFootingAndClearance(GameTestHelper helper) {
        var level=helper.getLevel();
        long saved=level.getDefaultClockTime();
        try {
            helper.setTime(6000);
            // Small 847 surface profiles. The view supplies blocks and light. The registry,
            // planet resident rows, natural rules and spawn boxes are the game's own.
            var shelf=new BlockPos(337,78,-6532);
            var edge=new BlockPos(338,78,-6536);
            var glacier=new BlockPos(-4778,194,-2314);
            var floe=new BlockPos(-2615,64,4877);
            var seal=coldResident(helper,"ice_shelf","grey_seal",MobCategory.CREATURE);
            var flock=coldResident(helper,"ice_shelf","snow_bunting",MobCategory.AMBIENT);
            coldResident(helper,"glacier","snow_bunting",MobCategory.AMBIENT);
            var snow=SNOW.view(level,shelf,"ice_shelf");
            var blue=new Site(Blocks.BLUE_ICE,0,false).view(level,glacier,"glacier");
            helper.assertTrue(allowed(snow,shelf,seal),"seal on exposed shelf snow");
            helper.assertTrue(allowed(snow,shelf,flock),"day flock on exposed shelf snow");
            helper.assertTrue(allowed(blue,glacier,flock),"day flock on blue glacier ice");
            var packed=new Site(Blocks.PACKED_ICE,0,false).view(level,glacier,"glacier");
            helper.assertTrue(allowed(packed,glacier,flock),"day flock on packed glacier ice");
            // The shelf rises one metre immediately south and southwest of this seal.
            var ridge=new Site(Blocks.SNOW_BLOCK,0,Feature.SHELF_STEP).view(level,edge,"ice_shelf");
            helper.assertTrue(allowed(ridge,edge,seal),"seal still fits beside snow step");
            helper.assertFalse(allowed(ridge,edge,flock),"flock clips adjacent raised snow");
            var covered=new Site(Blocks.SNOW_BLOCK,0,Feature.CANOPY).view(level,shelf,"ice_shelf");
            helper.assertFalse(allowed(covered,shelf,flock),"flock under cover");
            var flooded=new Site(Blocks.SNOW_BLOCK,2,false).view(level,shelf,"ice_shelf");
            helper.assertFalse(allowed(flooded,shelf,seal),"submerged seal spawn");
            helper.assertFalse(allowed(flooded,shelf,flock),"submerged bunting spawn");

            var frostling=coldResident(helper,"frozen_ocean","frostling",MobCategory.CREATURE);
            var ice=new Site(Blocks.ICE,0,false).view(level,floe,"frozen_ocean");
            helper.assertTrue(allowed(ice,floe,frostling),"frostling on sea ice");
            for(var sea:List.of("frozen_ocean","deep_frozen_ocean")) {
                var whale=coldResident(helper,sea,"narwhal",MobCategory.WATER_CREATURE);
                var bed=floe.below(16);
                var at=bed.above(8);
                helper.assertTrue(allowed(new Site(Blocks.STONE,16,false).view(level,bed,sea),at,whale),
                        sea+" lost open water at 16 blocks");
                helper.assertFalse(allowed(new Site(Blocks.STONE,15,false).view(level,bed,sea),at,whale),
                        sea+" accepted only 15 blocks of water");
            }
            helper.setTime(18000);
            helper.assertFalse(allowed(snow,shelf,flock),"daylight rule lost on shelf");
            helper.assertFalse(allowed(blue,glacier,flock),"daylight rule lost on glacier");
        } finally {
            helper.setTime(saved);
        }
        helper.succeed();
    }

    private static EntityType<?> coldResident(GameTestHelper helper,String biome,String id,MobCategory category) {
        var row=BiomeResidents.BIOMES.get(biome);
        String namespace=biome.endsWith("frozen_ocean")?"minecraft":"realistic_worldgen";
        helper.assertTrue(row!=null&&row.namespace().equals(namespace),"missing "+namespace+":"+biome);
        var type=animal(id);
        var rows=VanillaWildlife.biomeChoices(biome,category,EMPTY,false,true);
        helper.assertTrue(VanillaWildlife.contains(rows,type),biome+" missing "+category+" resident "+id);
        return type;
    }

    @GameTest
    public void ventSearchUsesOnlyLoadedEvidence(GameTestHelper helper) {
        var here=new BlockPos(0,30,4);
        var blocks=new HashMap<BlockPos,Block>();
        var loaded=new HashSet<>(Set.of("0,0"));
        int[] checks={0};
        var sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                    case "hasChunk" -> {
                        checks[0]++;
                        yield loaded.contains(args[0]+","+args[1]);
                    }
                    case "getFluidState","getBlockState" -> {
                        var p=(BlockPos)args[0];
                        if(!loaded.contains((p.getX()>>4)+","+(p.getZ()>>4)))
                            throw new AssertionError("vent search read unloaded "+p);
                        var state=blocks.getOrDefault(p,Blocks.WATER).defaultBlockState();
                        yield method.getName().equals("getFluidState")?state.getFluidState():state;
                    }
                    default -> throw new AssertionError(method);
                });
        // The 9x9 cell search itself fits. Its outer row can still ask for a wall to the north.
        helper.assertFalse(YetiCrabCluster.hasSite(sea,here.east(4)),"open water");
        helper.assertTrue(checks[0]<=4,"chunk availability checked per cell");
        for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)
            blocks.put(here.offset(2,dy,dz),WorldgenContent.SULFIDE);
        blocks.put(here.west(),WorldgenContent.SULFIDE_VENT);
        helper.assertFalse(YetiCrabCluster.hasVentSite(sea,here),"hidden smoker");
        loaded.add("-1,0");
        helper.assertTrue(YetiCrabCluster.hasVentSite(sea,here),"loaded smoker across seam");
        loaded.remove("-1,0");
        helper.assertFalse(YetiCrabCluster.hasVentSite(sea,here),"unloaded again");
        blocks.put(here.east(2).above(6),WorldgenContent.SULFIDE_VENT);
        helper.assertTrue(YetiCrabCluster.hasSite(sea,here),"upper vent supports settling");
        helper.assertFalse(YetiCrabCluster.hasVentSite(sea,here),"upper vent outside initial spawn window");
        blocks.put(here.east(2).above(4),WorldgenContent.SULFIDE_VENT);
        helper.assertTrue(YetiCrabCluster.hasVentSite(sea,here),"complete near-side site");

        var wall=here.west();
        blocks.remove(wall);
        helper.assertTrue(YetiCrabCluster.anchored(sea,wall),"missing neighbour defers a saved cluster's wall check");
        loaded.add("-1,0");
        helper.assertFalse(YetiCrabCluster.anchored(sea,wall),"visible broken wall releases the cluster");
        blocks.put(wall,WorldgenContent.SULFIDE);
        helper.assertTrue(YetiCrabCluster.anchored(sea,wall),"visible intact wall holds the cluster");

        // The best wall is four cells away. Its only orifice is another three across a negative corner.
        var corner=new BlockPos(-10,30,-10);
        blocks.clear();
        loaded.clear();
        loaded.add("-1,-1");
        for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)
            blocks.put(corner.offset(-3,dy,-4+dz),WorldgenContent.SULFIDE);
        blocks.put(corner.offset(-7,0,-7),WorldgenContent.SULFIDE_VENT);
        helper.assertFalse(YetiCrabCluster.hasSite(sea,corner),"unavailable diagonal orifice");
        loaded.add("-2,-2");
        helper.assertTrue(YetiCrabCluster.hasSite(sea,corner),"diagonal orifice at maximum settling reach");
        helper.assertFalse(YetiCrabCluster.hasVentSite(sea,corner),"settling reach does not expand natural spawning");
        helper.succeed();
    }

    @GameTest
    public void unsuitableSurfacesStillRejectResidentAnimals(GameTestHelper helper) {
        var level=helper.getLevel();
        var bed=helper.absolutePos(new BlockPos(2,2,2));
        helper.assertFalse(allowed(SAND.view(level,bed,"beach"),bed,animal("mole_crab")),"dry sand");
        helper.assertFalse(allowed(POOL.view(level,bed,"mangrove_swamp"),bed,animal("manatee")),"no forage");
        helper.assertFalse(allowed(POOL.view(level,bed,"inland_delta"),bed,animal("hippo")),"too deep");
        helper.assertFalse(allowed(GRASS.view(level,bed,"bamboo_jungle"),bed,animal("malayan_colugo")),"no canopy");
        helper.assertFalse(allowed(DEEP.view(level,bed,"hydrothermal_vents"),bed,animal("yeti_crab_cluster")),"no wall");
        helper.assertFalse(allowed(CAVE.view(level,bed,"ice_caves"),bed,animal("frostling")),"no ice");
        helper.assertFalse(allowed(ROCK.view(level,bed,"deep_dark"),bed,animal("cave_cricket")),"no cave");
        helper.assertFalse(allowed(CAVE.view(level,bed,"deep_dark"),bed,animal("bat_colony")),"no ceiling at head");
        helper.assertFalse(allowed(CAVE.view(level,bed,"deep_dark"),bed,animal("blind_cave_fish")),"dry ledge");
        helper.assertFalse(allowed(POOL.view(level,bed,"deep_ocean"),bed.above(),animal("oarfish")),"shallow");
        helper.assertFalse(allowed(POOL.view(level,bed,"deep_ocean"),bed.above(),animal("anglerfish")),"sunlit water");
        helper.assertFalse(allowed(POOL.view(level,bed,"deep_ocean"),bed,animal("hagfish")),"shallow bed");
        helper.assertFalse(allowed(ROCK.view(level,bed,"pale_garden"),bed,animal("cave_woodrat")),"wrong biome");
        // Brine is optional in the standalone mobs mod. Where present it has
        // the water tag, but only the ocean just above it supports swimmers.
        BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen","brine")).ifPresent(brine->{
            var pool=new Site(Blocks.STONE,40,false,5,brine).view(level,bed,"brine_pool");
            var swimmers=new HashSet<String>();
            for(String id:BiomeResidents.BIOMES.get("brine_pool").species()) {
                var type=animal(id);
                helper.assertFalse(allowed(pool,bed.above(4),type),"inside brine "+id);
                if(allowed(pool,bed.above(7),type))swimmers.add(id);
            }
            helper.assertTrue(swimmers.size()>=5,"few swimmers over brine "+swimmers);
        });
        helper.succeed();
    }
}
