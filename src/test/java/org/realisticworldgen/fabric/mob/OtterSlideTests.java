package org.realisticworldgen.fabric.mob;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.RiverOtter;

import static org.junit.jupiter.api.Assertions.*;

class OtterSlideTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final BlockPos TOP=new BlockPos(-5,65,-2);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int missing=Integer.MIN_VALUE;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk" -> (int)args[0]!=missing;
                case "getMinY" -> -64;
                case "getHeight" -> 384;
                case "getBlockState" -> {
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"read into an unloaded chunk");
                    yield blocks.getOrDefault(p,Blocks.AIR.defaultBlockState());
                }
                case "getFluidState" -> blocks.getOrDefault(args[0],Blocks.AIR.defaultBlockState()).getFluidState();
                default -> {
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    /** Mask bits 1..length identify one-block falls. The last fall can be straight into water. */
    private BlockPos make(Direction way,int length,int mask) {
        blocks.clear();
        var p=TOP;
        for(int i=0;i<length;i++) {
            blocks.put(p,(i%2==1?Blocks.GRASS_BLOCK:Blocks.SAND).defaultBlockState());
            if(i==1)blocks.put(p.above(),Blocks.FERN.defaultBlockState());
            p=p.relative(way).below((mask>>(i+1))&1);
        }
        for(int j=0;j<=3;j++) {
            var water=p.relative(way,j);
            blocks.put(water,Blocks.WATER.defaultBlockState());
            blocks.put(water.below(),Blocks.WATER.defaultBlockState());
        }
        return p;
    }

    @Test void repeatedTerracesResolveAtTheSurfaceInAllDirections() {
        for(var way:Direction.Plane.HORIZONTAL) {
            make(way,5,0b10100);
            var slide=OtterSlide.find(level,TOP);
            assertEquals(new OtterSlide(TOP,way,5,0b10100),slide);
            var before=Map.copyOf(blocks);
            for(int i=0;i<SlideGoal.RUNS;i++)assertTrue(slide.intact(level));
            assertEquals(before,blocks);
        }
    }

    @Test void glideWithGravityAndMinecraftBlockCollisionsReachesWaterWithinPoseBudget() {
        int runs=0,first=100,last=0;
        for(var way:Direction.Plane.HORIZONTAL)for(int length=3;length<=7;length++) {
            for(int mask=2;mask<(2<<length);mask+=2) {
                if(Integer.bitCount(mask)>5)continue;
                var water=make(way,length,mask);
                var lane=OtterSlide.find(level,TOP);
                assertNotNull(lane);
                for(double width:new double[]{.8,.4}) {
                    int ticks=enter(lane,water,width);
                    assertTrue(ticks>=4&&ticks<=SlideGoal.RUN_TICKS);
                    first=Math.min(first,ticks);
                    last=Math.max(last,ticks);
                    runs++;
                }
            }
        }
        assertEquals(1872,runs);
        assertTrue(first>=4&&last<=SlideGoal.RUN_TICKS);
    }

    private int enter(OtterSlide lane,BlockPos water,double width) {
        var start=Vec3.atBottomCenterOf(TOP.above()).add(0,blocks.get(TOP).is(Blocks.MUD)?-.125:0,0);
        assertTrue(lane.aligned(start));
        double r=width*.5;
        var box=new AABB(-r,0,-r,r,.55,r).move(start);
        var solids=new ArrayList<VoxelShape>();
        blocks.forEach((p,s)->{
            var shape=s.getCollisionShape(level,p);
            if(!shape.isEmpty())solids.add(shape.move(p.getX(),p.getY(),p.getZ()));
        });
        var velocity=Vec3.ZERO;
        for(int tick=1;tick<=SlideGoal.RUN_TICKS;tick++) {
            var feet=new Vec3(box.getCenter().x,box.minY,box.getCenter().z);
            var move=lane.glide(feet,velocity,width);
            assertNotNull(move,()->lane+" at "+feet);
            var dy=Shapes.collide(Direction.Axis.Y,box,solids,move.y);
            box=box.move(0,dy,0);
            assertEquals(move.x,Shapes.collide(Direction.Axis.X,box,solids,move.x),1e-6);
            assertEquals(move.z,Shapes.collide(Direction.Axis.Z,box,solids,move.z),1e-6);
            box=box.move(move.x,0,move.z);
            velocity=new Vec3(move.x*.91,((dy==move.y?dy:0)-.08)*.98,move.z*.91);
            for(int j=0;j<=3;j++) {
                var p=water.relative(lane.way(),j);
                if(box.intersects(new AABB(0,0,0,1,8./9,1).move(p.getX(),p.getY(),p.getZ())))return tick;
            }
        }
        return fail("missed pool "+lane);
    }

    @Test void noWaterloggedShelfShallowPuddleIceLidOrUnderwaterRoof() {
        var water=make(Direction.EAST,4,0b1010);
        for(var hazard:new BlockState[]{Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true),
                Blocks.ICE.defaultBlockState(),Blocks.BUBBLE_COLUMN.defaultBlockState()}) {
            blocks.put(water,hazard);
            assertNull(OtterSlide.find(level,TOP));
        }
        make(Direction.EAST,4,0b1010);
        blocks.put(water.east().below(),Blocks.SAND.defaultBlockState());
        assertNull(OtterSlide.find(level,TOP));
        make(Direction.EAST,4,0b1010);
        blocks.put(water.above(),Blocks.LILY_PAD.defaultBlockState());
        assertNull(OtterSlide.find(level,TOP));
    }

    @Test void excludesFlatShoresCliffsAndArtificialLanes() {
        make(Direction.SOUTH,4,0);
        assertNull(OtterSlide.find(level,TOP));
        make(Direction.NORTH,2,2);
        assertNull(OtterSlide.find(level,TOP));
        make(Direction.EAST,6,126);
        assertNull(OtterSlide.find(level,TOP));
        make(Direction.WEST,5,0b10100);
        blocks.remove(TOP.west(2).below());
        assertNull(OtterSlide.find(level,TOP));
        make(Direction.WEST,5,0b10100);
        blocks.put(TOP.west(2).below(),Blocks.OAK_PLANKS.defaultBlockState());
        assertNull(OtterSlide.find(level,TOP));
    }

    @Test void changedSlopeOrUnloadedCoastCancelsEvenIfLaunchStillLooksGood() {
        var water=make(Direction.EAST,4,0b1010);
        var lane=OtterSlide.find(level,TOP);
        assertNotNull(lane);
        assertEquals(-1,water.getX());
        missing=0;
        assertFalse(lane.intact(level));
        assertNull(OtterSlide.find(level,TOP));
        missing=-1;
        assertFalse(lane.intact(level));
        assertNull(OtterSlide.find(level,TOP));
        missing=Integer.MIN_VALUE;
        blocks.put(water.east(2).above(),Blocks.OAK_LOG.defaultBlockState());
        assertFalse(lane.intact(level));
        make(Direction.EAST,4,0b1100);
        assertNotNull(OtterSlide.find(level,TOP));
        assertFalse(lane.intact(level));
    }

    @Test void navigationRequiresThePaddedRegionEvenWhenTheEntireSlideIsLoaded() {
        make(Direction.EAST,5,20);
        assertTrue(SlideGoal.pathLoaded(level,TOP));
        for(int chunk:new int[]{-2,1}) {
            missing=chunk;
            assertNotNull(OtterSlide.find(level,TOP));
            assertFalse(SlideGoal.pathLoaded(level,TOP));
        }
    }

    @Test void softMudNeedsAFlushOrDescendingExit() {
        make(Direction.WEST,5,0b10100);
        blocks.put(TOP,Blocks.MUD.defaultBlockState());
        assertNull(OtterSlide.find(level,TOP));
        blocks.put(TOP.west(),Blocks.MUD.defaultBlockState());
        assertTrue(enter(OtterSlide.find(level,TOP),TOP.west(5).below(2),.8)>4);
    }

    @Test void aShoveOrOffsetCannotSteerBackThroughTheBank() {
        make(Direction.NORTH,3,2);
        var lane=OtterSlide.find(level,TOP);
        var p=Vec3.atBottomCenterOf(TOP.above());
        assertTrue(lane.aligned(p));
        assertFalse(lane.aligned(p.add(.32,0,0)));
        assertNull(lane.glide(p.add(.11,0,0),Vec3.ZERO,.8));
        assertNull(lane.glide(p,new Vec3(.52,0,0),.8));
        assertNull(lane.glide(p,new Vec3(0,.4,0),.8));
        assertNull(lane.glide(p.add(0,0,-6),Vec3.ZERO,.8));
        assertFalse(RiverOtter.slideWanted(.9F,true));
        assertFalse(RiverOtter.slideWanted(.6F,false));
        assertTrue(RiverOtter.slideWanted(.75F,false));
        assertFalse(SlideGoal.gapPassed(2499,100,RiverOtter.SLIDE_GAP));
        assertTrue(SlideGoal.gapPassed(2500,100,RiverOtter.SLIDE_GAP));
    }
}
