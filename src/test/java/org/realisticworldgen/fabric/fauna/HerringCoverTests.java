package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HerringCoverTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 START=new Vec3(14.5,44.5,7.5);
    private static final Vec3 SEAL=START.add(-2.5,0,0),CHASE=new Vec3(.11,0,0);
    private static final BlockPos STEM=BlockPos.containing(START).east(2);
    private final Map<BlockPos,BlockState> bed=new HashMap<>();
    private int reads,missing=Integer.MIN_VALUE;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk" -> (int)args[0]!=missing;
                case "getMinY" -> -64;
                case "getHeight" -> 384;
                case "getBlockState" -> {
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"unloaded water read");
                    reads++;
                    yield bed.getOrDefault(p,Blocks.WATER.defaultBlockState());
                }
                default -> {
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private static AABB body(Vec3 p) {
        return new AABB(p,p).inflate(Herring.WIDTH*.5,Herring.HEIGHT*.5,Herring.WIDTH*.5);
    }

    private HerringCover find() {
        return HerringCover.find(sea,body(START),SEAL,CHASE,7,100,.5F);
    }

    @Test void onlyAnActualClosingFishEaterInTheAlarmPocket() {
        assertTrue(HerringCover.hunter(FoodWeb.GREY_SEAL,1));
        assertTrue(HerringCover.hunter(FoodWeb.DOLPHIN,1));
        assertTrue(HerringCover.hunter(FoodWeb.FLOUNDER,1));
        assertFalse(HerringCover.hunter(FoodWeb.HERRING,1));
        assertFalse(HerringCover.hunter(FoodWeb.FLOUNDER,1.2));
        assertFalse(HerringCover.hunter("minecraft:player",1));
        assertFalse(HerringCover.hunter("minecraft:cod",1));
        for(var velocity:new Vec3[]{Vec3.ZERO,CHASE.scale(-1),new Vec3(0,0,.15),new Vec3(.024,0,0)})
            assertNull(HerringCover.find(sea,body(START),SEAL,velocity,7,100,.5F));
        assertNull(HerringCover.find(sea,body(START),SEAL.add(-1.51,0,0),CHASE,7,100,.5F));
        assertNull(HerringCover.find(sea,body(START),SEAL.add(0,2.01,0),CHASE,7,100,.5F));
        assertEquals(0,reads);
    }

    @Test void dartIntoLiveGrassOrKelpWithAnExistingFlankFlashAndCoastToAStop() {
        for(var way:Direction.Plane.HORIZONTAL)for(int kind=0;kind<4;kind++)for(float phase:new float[]{.1F,.9F}) {
            bed.clear();
            var along=Vec3.atLowerCornerOf(way.getUnitVec3i());
            var at=BlockPos.containing(START).relative(way,2).below(kind==0?1:0);
            switch(kind) {
                case 0 -> bed.put(at,Blocks.SEAGRASS.defaultBlockState());
                case 1 -> {
                    bed.put(at,Blocks.TALL_SEAGRASS.defaultBlockState().setValue(
                            net.minecraft.world.level.block.TallSeagrassBlock.HALF,DoubleBlockHalf.UPPER));
                    bed.put(at.below(),Blocks.TALL_SEAGRASS.defaultBlockState());
                }
                case 2 -> bed.put(at,Blocks.KELP.defaultBlockState());
                case 3 -> {
                    bed.put(at,Blocks.KELP_PLANT.defaultBlockState());
                    bed.put(at.above(),Blocks.KELP.defaultBlockState());
                }
            }
            bed.put(kind==1?at.below(2):at.below(),Blocks.SAND.defaultBlockState());
            Vec3 fish=START,seal=fish.subtract(along.scale(2.5)),chase=along.scale(.11);
            var dart=HerringCover.find(sea,body(fish),seal,chase,7,100,phase);
            assertNotNull(dart);
            assertEquals(at,BlockPos.containing(dart.target()));
            var bank=new HerringBank();
            float yaw=PelagicFish.bearing(along)+90;
            bank.tick(yaw,true);
            int ticks=0;
            for(;ticks<HerringCover.DURATION;ticks++) {
                var v=dart.stroke(sea,body(fish),seal,chase,7,100+ticks);
                if(v==null)break;
                assertTrue(v.dot(fish.subtract(seal))>0);
                assertTrue(v.length()<=.170001);
                yaw=Mth.approachDegrees(yaw,PelagicFish.bearing(v),48);
                bank.tick(yaw,true);
                if(ticks==0)assertTrue(bank.strength()>.9);
                // AbstractFish travel adds up to .01 from the old swim order before the move.
                fish=fish.add(v).subtract(along.scale(.01));
                seal=seal.add(chase);
            }
            assertEquals(at,BlockPos.containing(fish));
            assertTrue(ticks>=9&&ticks<=HerringCover.DURATION);
            assertNull(dart.stroke(sea,body(fish),seal,chase,7,100+ticks));
            assertNull(HerringCover.find(sea,body(fish),seal,chase,7,210,phase));
        }
    }

    @Test void nearestCoverWinsAndOffAxisFishFanOutWithoutTurningTowardTheHunter() {
        bed.put(STEM,Blocks.KELP.defaultBlockState());
        bed.put(STEM.west(),Blocks.KELP_PLANT.defaultBlockState());
        assertEquals(STEM.west(),BlockPos.containing(find().target()));
        bed.clear();
        bed.put(STEM.west().north(),Blocks.SEAGRASS.defaultBlockState());
        bed.put(STEM.west().south(),Blocks.SEAGRASS.defaultBlockState());
        var a=HerringCover.find(sea,body(START),SEAL,CHASE,7,100,.1F);
        var b=HerringCover.find(sea,body(START),SEAL,CHASE,7,100,.9F);
        assertNotNull(a);
        assertNotNull(b);
        assertTrue(a.target().distanceTo(b.target())>1);
        assertTrue(a.target().x>START.x&&b.target().x>START.x);
        bed.clear();
        bed.put(BlockPos.containing(START).west(),Blocks.KELP.defaultBlockState());
        assertNull(find());
    }

    @Test void noBlindDashAcrossStoneDryCellsWaterloggedSlabsOrMissingWater() {
        bed.put(STEM,Blocks.KELP.defaultBlockState());
        for(var obstacle:new BlockState[]{Blocks.STONE.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                Blocks.BUBBLE_COLUMN.defaultBlockState(),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,4),
                Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true)}) {
            for(var p:new BlockPos[]{STEM.west(),STEM.west(3)}) {
                bed.put(p,obstacle);
                assertNull(find());
                bed.remove(p);
            }
        }
        var lane=find();
        assertNotNull(lane);
        missing=1;
        assertNull(find());
        assertNull(lane.stroke(sea,body(START),SEAL,CHASE,7,101));
        missing=0;
        assertNull(find());
        assertNull(lane.stroke(sea,body(START),SEAL,CHASE,7,101));
    }

    @Test void fullShoulderAndFinMustFitEvenAlongsideAHealthyStem() {
        var fish=body(START.add(0,0,.42));
        var seal=SEAL.add(0,0,.42);
        bed.put(STEM,Blocks.KELP.defaultBlockState());
        assertNotNull(HerringCover.find(sea,fish,seal,CHASE,7,100,.5F));
        bed.put(STEM.west().south(),Blocks.OAK_LOG.defaultBlockState());
        assertNull(HerringCover.find(sea,fish,seal,CHASE,7,100,.5F));
        assertNotNull(find());
        reads=0;
        assertNull(HerringCover.find(sea,fish.inflate(.2),SEAL,CHASE,7,100,.5F));
        assertEquals(0,reads);
    }

    @Test void coverLossNewBarrierChangeOfHunterOrRetreatReleasesTheFish() {
        bed.put(STEM,Blocks.KELP.defaultBlockState());
        var lane=find();
        assertNotNull(lane);
        var fish=body(START.add(.4,0,0));
        assertNotNull(lane.stroke(sea,fish,SEAL,CHASE,7,103));
        reads=0;
        assertNull(lane.stroke(sea,fish,SEAL,CHASE,9,103));
        assertNull(lane.stroke(sea,fish,SEAL,CHASE.scale(-1),7,103));
        assertNull(lane.stroke(sea,fish,SEAL,CHASE,7,116));
        assertNull(lane.stroke(sea,fish,SEAL,CHASE,7,99));
        assertNull(lane.stroke(sea,fish,START.add(1,0,0),CHASE.scale(-1),7,103));
        assertEquals(0,reads);
        bed.put(STEM.west(),Blocks.GLASS.defaultBlockState());
        assertNull(lane.stroke(sea,fish,SEAL,CHASE,7,103));
        bed.clear();
        assertNull(lane.stroke(sea,fish,SEAL,CHASE,7,103));
        reads=0;
        assertNull(find());
        assertTrue(reads<=18,"bounded open water miss "+reads);
    }
}
