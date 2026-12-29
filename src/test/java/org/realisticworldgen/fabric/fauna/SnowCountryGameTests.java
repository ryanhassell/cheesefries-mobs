package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ProblemReporter;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrackingIceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Penguin;
import org.realisticworldgen.fabric.PenguinContent;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.planet.season.SeasonCoat;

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

    @GameTest(skyAccess=true)
    public void stoatsAvoidBrittleCrevasseRoofs(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(2,3,2));
        var floor=level.getBlockState(pos.below());
        var under=level.getBlockState(pos.below(2));
        var row=SmallFaunaStock.byId("stoat");
        var cold=in(helper,Biomes.SNOWY_PLAINS);
        try {
            level.setBlock(pos.below(2),Blocks.AIR.defaultBlockState(),2);
            for(int age=0;age<=CrackingIceBlock.MAX_AGE;age++) {
                var roof=Blocks.BRITTLE_ICE.defaultBlockState().setValue(CrackingIceBlock.AGE,age);
                level.setBlock(pos.below(),roof,2);
                check(helper,pos,Biomes.SNOWY_PLAINS,StoatContent.TYPE,false);
                helper.assertFalse(SpawnPlacements.checkSpawnRules(StoatContent.TYPE,cold,EntitySpawnReason.NATURAL,
                        pos,level.getRandom()),"registered stoat on "+roof);
                helper.assertFalse(row.acceptsAt(level,pos,false),"stocked stoat on "+roof);
                helper.assertTrue(level.getBlockState(pos.below())==roof,"roof changed by spawn check");
            }
            level.setBlock(pos.below(2),Blocks.WATER.defaultBlockState(),2);
            check(helper,pos,Biomes.SNOWY_PLAINS,StoatContent.TYPE,true);
            helper.assertTrue(row.acceptsAt(level,pos,false),"ice over water excluded");
            level.setBlock(pos.below(2),Blocks.AIR.defaultBlockState(),2);
            level.setBlock(pos.below(),Blocks.BLUE_ICE.defaultBlockState(),2);
            check(helper,pos,Biomes.SNOWY_PLAINS,StoatContent.TYPE,true);
            helper.assertTrue(row.acceptsAt(level,pos,false),"solid overhang excluded");
        } finally {
            level.setBlock(pos.below(2),under,2);
            level.setBlock(pos.below(),floor,2);
        }
        helper.succeed();
    }

    @GameTest(skyAccess=true)
    public void ptarmiganWalkAndSettleOnSnowShelves(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(2,3,2));
        var floor=level.getBlockState(pos.below());
        var feet=level.getBlockState(pos);
        try {
            level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),2);
            for(var snow:new Block[]{Blocks.SNOW,WorldgenContent.SURFACE_SNOW}) {
                for(int depth=1;depth<=8;depth++) {
                    var layer=snow.defaultBlockState().setValue(SnowLayerBlock.LAYERS,depth);
                    level.setBlock(pos,layer,2);
                    helper.assertTrue(level.getBlockState(pos)==layer,"missing shelf "+layer);
                    helper.assertTrue(Ptarmigan.snowAt(level,pos)&&Ptarmigan.bathSurface(level,pos),"settle on "+layer);
                    var support=depth==1?pos.below():pos;
                    helper.assertTrue(GroundStroll.standable(level,support,Ptarmigan::ground),"walk on "+layer);
                }
            }
            level.setBlock(pos.below(),Blocks.SNOW_BLOCK.defaultBlockState(),2);
            for(var powder:new Block[]{Blocks.POWDER_SNOW,WorldgenContent.POWDER_SNOW_LAYER}) {
                level.setBlock(pos,powder.defaultBlockState(),2);
                helper.assertTrue(level.getBlockState(pos).is(powder),"missing powder control");
                helper.assertFalse(Ptarmigan.snowAt(level,pos)||Ptarmigan.bathSurface(level,pos),"settled in powder");
                helper.assertFalse(GroundStroll.standable(level,pos.below(),Ptarmigan::ground),"walked into powder");
            }
            level.setBlock(pos.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
            level.setBlock(pos,Blocks.WITHER_ROSE.defaultBlockState(),2);
            helper.assertFalse(GroundStroll.standable(level,pos.below(),Ptarmigan::ground),"walked into wither rose");
            level.setBlock(pos,Blocks.SHORT_GRASS.defaultBlockState(),2);
            helper.assertTrue(GroundStroll.standable(level,pos.below(),Ptarmigan::ground),"ordinary grass browse");
        } finally {
            level.setBlock(pos.below(),floor,2);
            level.setBlock(pos,feet,2);
        }
        helper.succeed();
    }

    @GameTest(skyAccess=true)
    public void ptarmiganNeedContactWithTheCurrentShelf(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(2,3,2));
        var floor=level.getBlockState(pos.below());
        var feet=level.getBlockState(pos);
        var roof=level.getBlockState(pos.above());
        var side=level.getBlockState(pos.east());
        var bird=PerchersContent.PTARMIGAN.create(level,EntitySpawnReason.COMMAND);
        try {
            level.setBlock(pos.below(),Blocks.BASALT.defaultBlockState(),2);
            var snow=WorldgenContent.SURFACE_SNOW.defaultBlockState();
            level.setBlock(pos,snow,2);
            bird.setPos(Vec3.atBottomCenterOf(pos));
            bird.setOnGround(true);
            helper.assertTrue(bird.standingOnSnow()&&GroundStroll.standable(level,pos.below(),Ptarmigan::ground),
                    "one-layer snow over basalt");
            level.setBlock(pos.east(),Blocks.STONE_SLAB.defaultBlockState(),2);
            bird.setPos(Vec3.atBottomCenterOf(pos).add(.42,.5,0));
            bird.setOnGround(true);
            helper.assertTrue(bird.isSupportedBy(pos.east()),"missing half-step support");
            helper.assertFalse(bird.standingOnSnow(),"standing on adjacent stone above snow");
            bird.setPos(Vec3.atBottomCenterOf(pos));
            bird.setOnGround(true);
            level.setBlock(pos,snow.setValue(SnowLayerBlock.LAYERS,8),2);
            helper.assertFalse(bird.standingOnSnow(),"snow grew through the feet");
            bird.setPos(Vec3.atBottomCenterOf(pos).add(0,.875,0));
            bird.setOnGround(true);
            helper.assertTrue(bird.standingOnSnow(),"landed on the new top");
            level.setBlock(pos.above(),Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP),2);
            helper.assertTrue(bird.standingOnSnow(),"room under upper slab");
            level.setBlock(pos.above(),Blocks.STONE.defaultBlockState(),2);
            helper.assertFalse(bird.standingOnSnow(),"head inside ceiling");
        } finally {
            level.setBlock(pos.east(),side,2);
            level.setBlock(pos.above(),roof,2);
            level.setBlock(pos.below(),floor,2);
            level.setBlock(pos,feet,2);
        }
        helper.succeed();
    }

    @GameTest
    public void ptarmiganRecheckRoostOnEitherGoalSchedule(GameTestHelper helper) {
        // Simulate a lost winter coat during a running roost, independent of the world's clock.
        var bird=PerchersContent.PTARMIGAN.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        bird.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,3,2))));
        bird.setOnGround(true);
        for(int start=40;start<=41;start++) {
            var goal=bird.new RoostGoal();
            bird.tickCount=start;
            bird.wearCoat(SeasonCoat.Coat.WINTER);
            goal.start();
            try {
                helper.assertTrue(bird.roost()==Ptarmigan.ROOST_DEPTH,"missing winter pose");
                bird.tickCount=start+2;
                helper.assertTrue(goal.canContinueToUse(),"should remain settled between checks");
                bird.wearCoat(SeasonCoat.Coat.SUMMER);
                boolean running=true;
                for(int age=4;age<=20&&running;age+=2) {
                    bird.tickCount=start+age;
                    running=goal.canContinueToUse();
                }
                helper.assertFalse(running,"stuck on tick parity "+(start&1));
            } finally {
                goal.stop();
            }
            helper.assertTrue(bird.roost()==0,"roost pose not cleared");
        }
        helper.succeed();
    }

    @GameTest
    public void iceWormRestsOnTheDustingAndSettlesWhenItMelts(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(2,2,2));
        var floor=level.getBlockState(pos.below());
        var original=level.getBlockState(pos);
        try {
            level.setBlock(pos.below(),Blocks.SNOW_BLOCK.defaultBlockState(),2);
            for(Block snow:new Block[]{Blocks.SNOW,WorldgenContent.SURFACE_SNOW}) {
                var layer=snow.defaultBlockState().setValue(SnowLayerBlock.LAYERS,1);
                level.setBlock(pos,layer,2);
                helper.assertTrue(layer.getCollisionShape(level,pos).isEmpty(),"one layer must allow the spawn box");
                double top=pos.getY()+layer.getShape(level,pos).max(Direction.Axis.Y);
                for(int route=0;route<3;route++) {
                    var worm=new IceWorm(IceWormContent.ICE_WORM,level) {
                        @Override protected long clockTime() {return 18000;}
                        @Override protected double surfaceAirC(BlockPos at) {return -2;}
                    };
                    worm.snapTo(pos,0,0);
                    if(route==0)VanillaWildlife.markNaturalLight(worm);
                    if(route==1)SmallFaunaStock.prepare(worm,worm.getX(),worm.getY(),worm.getZ(),0);
                    worm.tick();
                    if(route==2) {
                        helper.assertTrue(worm.getY()==pos.getY()&&worm.relocations()==0,"moved untracked worm");
                        continue;
                    }
                    helper.assertTrue(worm.blockPosition().equals(pos)&&worm.getY()==top
                            &&worm.getBoundingBox().minY==top&&worm.isPickable(),"buried worm on "+snow);
                    for(int tick=1;tick<FlatSprite.CHECK_EVERY;tick++)worm.tick();
                    helper.assertTrue(worm.relocations()==1&&!worm.leaving(),"steady dusting");
                    level.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
                    for(int tick=0;tick<FlatSprite.CHECK_EVERY;tick++)worm.tick();
                    helper.assertTrue(worm.getY()==pos.getY()&&worm.relocations()==2,"floating worm after melt");
                    level.setBlock(pos,layer,2);
                    for(int tick=0;tick<FlatSprite.CHECK_EVERY;tick++)worm.tick();
                    helper.assertTrue(worm.getY()==top&&worm.relocations()==3,"buried after fresh snow");
                }
            }
        } finally {
            level.setBlock(pos.below(),floor,2);
            level.setBlock(pos,original,2);
        }
        helper.succeed();
    }

    @GameTest(skyAccess=true)
    public void coldResidentsNeedSafeFootingOverCracks(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(2,5,2));
        var original=new LinkedHashMap<BlockPos,BlockState>();
        for(int i=1;i<=4;i++)original.put(pos.below(i),level.getBlockState(pos.below(i)));
        var emperor=PenguinContent.EMPEROR_PENGUIN.create(level,EntitySpawnReason.COMMAND);
        var stock=SmallFaunaStock.byId("frostling");
        try {
            emperor.setPos(Vec3.atBottomCenterOf(pos));
            for(int age=0;age<=CrackingIceBlock.MAX_AGE;age++) {
                var lid=Blocks.BRITTLE_ICE.defaultBlockState().setValue(CrackingIceBlock.AGE,age);
                level.setBlock(pos.below(),lid,2);
                level.setBlock(pos.below(2),Blocks.AIR.defaultBlockState(),2);
                level.setBlock(pos.below(3),Blocks.AIR.defaultBlockState(),2);
                for(var support:new Block[]{Blocks.AIR,Blocks.BLUE_ICE}) {
                    level.setBlock(pos.below(4),support.defaultBlockState(),2);
                    boolean safe=support==Blocks.BLUE_ICE;
                    check(helper,pos,Biomes.FROZEN_OCEAN,FrostlingContent.TYPE,safe);
                    helper.assertTrue(stock.acceptsAt(level,pos,false)==safe,"frostling stock "+lid+" over "+support);
                    for(var reason:new EntitySpawnReason[]{EntitySpawnReason.NATURAL,EntitySpawnReason.CHUNK_GENERATION})
                        helper.assertTrue(emperor.checkSpawnRules(level,reason)==safe,reason+" emperor "+lid+" over "+support);
                    helper.assertTrue(emperor.checkSpawnRules(level,EntitySpawnReason.SPAWN_ITEM_USE),"egg rejected");
                    helper.assertTrue(level.getBlockState(pos.below())==lid,"changed the roof");
                }
                level.setBlock(pos.below(2),Blocks.WATER.defaultBlockState(),2);
                check(helper,pos,Biomes.FROZEN_OCEAN,FrostlingContent.TYPE,true);
                helper.assertTrue(emperor.checkSpawnRules(level,EntitySpawnReason.NATURAL),"ice over water");
            }
        } finally {
            original.forEach((at,state)->level.setBlock(at,state,2));
        }
        helper.succeed();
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

    private static void courtSnapshot(Penguin bird,Penguin mate,int ticks) {
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,bird.registryAccess());
        bird.addAdditionalSaveData(out);
        var data=out.buildResult();
        data.store("Mate",UUIDUtil.CODEC,mate.getUUID());
        data.putInt("Courted",ticks);
        bird.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,bird.registryAccess(),data));
        bird.setNoAi(true);
        bird.tickCount=40;
    }

    @GameTest
    public void returningEmperorCannotGiveANewPairASecondEgg(GameTestHelper helper) {
        var level=helper.getLevel();
        var type=PenguinContent.EMPEROR_PENGUIN;
        // The lower UUID lays. Recreate a returning layer and the pair formed while it was away.
        var adults=java.util.stream.Stream.generate(()->type.create(level,EntitySpawnReason.COMMAND)).limit(3)
                .sorted(java.util.Comparator.comparing(Penguin::getUUID)).toList();
        var old=adults.get(0);
        var layer=adults.get(1);
        var carrier=adults.get(2);
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,2)));
        try {
            for(int i=0;i<adults.size();i++) {
                var bird=adults.get(i);
                bird.snapTo(at.add(i-1,0,0));
                helper.assertTrue(level.addFreshEntity(bird),"loaded emperor");
            }
            courtSnapshot(old,layer,Penguin.COURT-40);
            courtSnapshot(layer,carrier,Penguin.COURT-40);
            courtSnapshot(carrier,layer,Penguin.COURT);
            layer.aiStep();
            helper.assertTrue(carrier.egg()&&!layer.egg(),"the reciprocal pair passes one egg");
            old.aiStep();
            helper.assertTrue(carrier.egg()&&!layer.egg()&&!old.egg(),"a stale mate must not pass a second egg");
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            old.addAdditionalSaveData(out);
            var state=out.buildResult();
            helper.assertTrue(!state.contains("Mate")&&state.getIntOr("Courted",-1)==0,"returning adult can pair again");
        } finally {
            for(var bird:adults)bird.discard();
        }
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
