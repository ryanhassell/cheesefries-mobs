package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SwimControl;

import static org.junit.jupiter.api.Assertions.*;

class CombJellySpacingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 here=new Vec3(15.5,10.1,4.5);
    private final Vec3 other=here.add(-.6,0,0);
    private final Vec3 away=CombJellySpacing.apart(here,other,1,2);
    private final Map<BlockPos,Block> cells=new HashMap<>();
    private int missing=Integer.MIN_VALUE,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"unloaded read");
                    reads++;
                    var block=cells.getOrDefault(p,Blocks.WATER);
                    var state=block.defaultBlockState();
                    yield block==Blocks.OAK_SLAB?state.setValue(BlockStateProperties.WATERLOGGED,true):state;
                }
                default->throw new AssertionError(m);
            });

    @Test void depthCorrectionAndTheWholeFlashRecoveryHavePriority() {
        assertFalse(CombJellySpacing.ready(10,Double.NaN,Double.NaN,0,0));
        assertFalse(CombJellySpacing.ready(10,11,6,0,0));
        assertFalse(CombJellySpacing.ready(10,13,9.5,0,0));
        assertFalse(CombJellySpacing.ready(10,13,6,1,0));
        assertFalse(CombJellySpacing.ready(10,13,6,0,1));
        assertTrue(CombJellySpacing.ready(10,13,6,0,0));
    }

    @Test void closePairRowsInOppositeDirectionsEvenAtTheSamePoint() {
        assertTrue(away.x>here.x);
        assertEquals(here.y,away.y);
        assertTrue(CombJellySpacing.apart(other,here,2,1).x<other.x);
        var a=CombJellySpacing.apart(here,here,5,6);
        var b=CombJellySpacing.apart(here,here,6,5);
        assertEquals(2.1,a.distanceTo(b),.00001);
        assertEquals(here,a.lerp(b,.5));
    }

    @Test void normalSpacingAndTheExistingReunionRingRemainDistinct() {
        assertNull(CombJellySpacing.apart(here,here.add(.95,0,0),1,2));
        assertNull(CombJellySpacing.apart(here,here.add(0,.7,0),1,2));
        var random=RandomSource.create(33);
        assertNull(CombJellyRules.cohesionTarget(0,0,3,0,random));
        var ring=CombJellyRules.cohesionTarget(0,0,5,0,random);
        double d=Math.hypot(ring[0]-5,ring[1]);
        assertTrue(d>=CombJellyRules.RING_MIN&&d<=CombJellyRules.RING_MAX);
    }

    @Test void checkBothMarginsAndTheLobesBeforeMoving() {
        assertTrue(CombJellySpacing.clear(sea,here,away));
        assertTrue(reads<=12);
        var end=BlockPos.containing(away);
        for(var block:new Block[]{Blocks.STONE,Blocks.OAK_SLAB,Blocks.AIR}) {
            cells.put(end,block);
            assertFalse(CombJellySpacing.clear(sea,here,away));
        }
        cells.clear();
        cells.put(end.above(),Blocks.AIR);
        assertFalse(CombJellySpacing.clear(sea,here,away));
        cells.clear();
        cells.put(end.below(),Blocks.SAND);
        assertFalse(CombJellySpacing.clear(sea,here,away));
        cells.clear();
        cells.put(end.south(),Blocks.STONE);
        assertFalse(CombJellySpacing.clear(sea,here.add(0,0,.25),away.add(0,0,.25)));
    }

    @Test void missingWaterAndDistantDestinationsAreRejectedBeforeAnyBlockRead() {
        missing=1;
        assertFalse(CombJellySpacing.clear(sea,here,away));
        assertFalse(CombJellySpacing.clear(sea,here,here.add(-3,0,0)));
        assertEquals(0,reads);
    }

    @Test void aThirdJellyOrAChangedNeighbourCanCancel() {
        assertTrue(CombJellySpacing.crowded(here,away,here.add(.50,0,.60)));
        assertFalse(CombJellySpacing.crowded(here,away,away.add(0,1,0)));
        assertTrue(CombJellySpacing.keep(sea,here,other,away,0));
        assertFalse(CombJellySpacing.keep(sea,here,here.add(.2,0,0),away,1));
        assertFalse(CombJellySpacing.keep(sea,here,here.add(-1.6,0,0),away,1));
        assertFalse(CombJellySpacing.keep(sea,here,other,away,40));
    }

    @Test void midCourseObstructionStopsTheActiveRoute() {
        var control=new MoveControl<>(null);
        var selector=new GoalSelector();
        var group=new CombJellyRoute(()->here,()->control,200) {
            boolean offered;
            @Override Vec3 choose() {
                if(offered)return null;
                offered=true;
                return away;
            }
            @Override boolean keep(Vec3 to,int age) {
                return CombJellySpacing.keep(sea,here,other,to,age);
            }
        };
        selector.addGoal(3,group);
        for(int i=0;i<4;i++)selector.tick();
        assertTrue(control.hasWanted());
        cells.put(BlockPos.containing(away),Blocks.STONE);
        selector.tick();
        assertFalse(control.hasWanted());
        assertFalse(group.canContinueToUse());
    }

    @Test void higherPriorityRouteSurvivesStoppingWanderAndReleasesControl() {
        var selector=new GoalSelector();
        var control=new MoveControl<>(null);
        var group=new CombJellyRoute(()->here,()->control,200) {
            boolean near;
            @Override Vec3 choose() {return near?away:null;}
        };
        var wander=new CombJellyRoute(()->here,()->control,300) {
            @Override Vec3 choose() {return other;}
        };
        selector.addGoal(5,wander);
        selector.addGoal(3,group);
        selector.tick();
        assertEquals(other.x,control.getWantedX());
        group.near=true;
        selector.tick();
        assertTrue(control.hasWanted());
        assertEquals(away.x,control.getWantedX());
        selector.disableControlFlag(Goal.Flag.MOVE);
        selector.tick();
        assertFalse(control.hasWanted());
    }

    @Test void turnBeforeThrustThenCoastWithoutSplittingTheGroup() {
        // Same ten-degree turn, normalized input, beat and drag as the
        // comb jelly's SwimControl. Start facing the close neighbour.
        for(float individual:new float[]{0,.23F,.55F,.99F}) {
            float yaw=90;
            Vec3 at=here,v=Vec3.ZERO;
            double speed=0;
            int pushing=0;
            for(int tick=0;tick<100;tick++) {
                if(tick%2==0) {
                    speed=at.distanceToSqr(away)>.25&&CombJellySpacing.keep(sea,at,other,away,tick/2)
                            ?CombJellySpacing.speed(at,away,yaw):0;
                }
                float bearing=(float)(Mth.atan2(away.z-at.z,away.x-at.x)*Mth.RAD_TO_DEG)-90;
                yaw+=Math.clamp(Mth.wrapDegrees(bearing-yaw),-10F,10F);
                double beat=Math.min(1,CombJellyRules.thrust(CombJellyRules.beat(tick,individual)));
                double push=CombJelly.MOVEMENT_SPEED*SwimControl.factor(CombJellyRules.DRIFT,CombJelly.MOVEMENT_SPEED)*speed*beat;
                if(push>0)pushing++;
                v=v.add(-Mth.sin(yaw*Mth.DEG_TO_RAD)*push,0,Mth.cos(yaw*Mth.DEG_TO_RAD)*push);
                at=at.add(v);
                v=v.scale(SwimControl.DRAG);
                assertTrue(at.x>=here.x);
                assertEquals(here.y,at.y);
                assertTrue(v.length()<=CombJellyRules.DRIFT+.00001);
                assertTrue(at.distanceTo(other)<CombJellyRules.GROUP_RADIUS);
            }
            assertTrue(pushing>0&&pushing<75);
            assertTrue(at.distanceTo(other)>1.1);
        }
    }
}
