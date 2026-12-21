package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BluegillFeintTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 HOME=new Vec3(15.5,64.5,8.5);
    private int reads;
    private boolean missing;
    private BlockState next;
    private final LevelReader pond=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->!missing||(int)args[0]!=1;
                case "getMinY"->-64;
                case "getHeight"->384;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertFalse(missing&&p.getX()>=16,"read outside loaded pond at "+p);
                    assertEquals(64,p.getY());
                    reads++;
                    yield p.getX()==16&&next!=null?next:Blocks.WATER.defaultBlockState();
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private static final class Move extends Goal {
        boolean wants=true,active;
        Move() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {return wants;}
        @Override public void start() {active=true;}
        @Override public void stop() {active=false;}
    }

    @Test void aNestCanInterruptAvoidanceButPanicAndFeedingStillInterruptTheGuard() {
        var goals=new GoalSelector();
        var panic=new Move();
        var snap=new Move();
        var avoid=new Move();
        var nest=new Move();
        var roam=new Move();
        panic.wants=snap.wants=nest.wants=false;
        goals.addGoal(0,panic);
        goals.addGoal(2,avoid);
        goals.addGoal(4,roam);
        goals.addGoal(1,snap);
        BluegillFeint.order(goals,nest,avoid);
        assertEquals(5,goals.getAvailableGoals().size());
        goals.tick();
        assertTrue(avoid.active);
        nest.wants=true;
        goals.tick();
        assertTrue(nest.active);
        assertFalse(avoid.active);
        snap.wants=true;
        goals.tick();
        assertTrue(snap.active);
        assertFalse(nest.active);
        snap.wants=false;
        goals.tick();
        assertTrue(nest.active);
        panic.wants=true;
        goals.tick();
        assertTrue(panic.active);
        assertFalse(nest.active);
        panic.wants=nest.wants=false;
        goals.tick();
        assertTrue(avoid.active);
        assertFalse(roam.active);
    }

    @Test void feintTracksTheHandSideThenReturnsWithoutClimbingOut() {
        for(int i=0;i<16;i++) {
            double a=i*Math.PI/8;
            Vec3 feet=HOME.add(.12,-.3,0);
            Vec3 hand=HOME.add(Math.cos(a)*2,2,Math.sin(a)*2);
            reads=0;
            var path=BluegillFeint.plan(pond,feet,HOME,hand);
            assertNotNull(path);
            assertTrue(reads<=4);
            int planned=reads;
            float yaw=179;
            for(int left=BluegillFeint.TICKS;left>0;left--) {
                float turn=path.turn(yaw,feet,left);
                assertTrue(Math.abs(Mth.wrapDegrees(turn-yaw))<=60.001);
                yaw=turn;
                var step=path.velocity(feet,left);
                assertTrue(step.length()<=.22001);
                feet=feet.add(step);
                assertTrue(feet.y>=64&&feet.y+.35<64.889);
                if(left==Bluegill.LUNGE_TICKS+1)
                    assertEquals(.95,feet.subtract(HOME).dot(new Vec3(Math.cos(a),0,Math.sin(a))),1e-5);
            }
            assertEquals(0,feet.distanceTo(HOME),1e-6);
            assertEquals(planned,reads,"no terrain scan while turning or returning");
        }
    }

    @Test void aLostTargetCanImmediatelyTurnBack() {
        var path=BluegillFeint.plan(pond,HOME,HOME,HOME.add(2,1,0));
        var feet=HOME.add(.44,0,0);
        assertTrue(path.velocity(feet,Bluegill.LUNGE_TICKS).x<0);
        assertEquals(Vec3.ZERO,path.velocity(feet,1));
        assertEquals(100,Bluegill.PLAYER_COOLDOWN);
        assertTrue(BluegillFeint.TICKS<Bluegill.LOOK);
        assertFalse(Bluegill.wantsNest(false,true,true,true));
        assertFalse(Bluegill.wantsNest(true,false,true,true));
        assertFalse(Bluegill.wantsNest(true,true,false,true));
        assertFalse(Bluegill.wantsNest(true,true,true,false));
    }

    @Test void noDartAcrossAShoreAnObstacleOrAnUnloadedBoundary() {
        Vec3 hand=HOME.add(2,1,0);
        assertNull(BluegillFeint.plan(pond,HOME.add(-1,0,0),HOME,hand));
        assertNull(BluegillFeint.plan(pond,HOME,HOME,HOME.add(0,1,0)));
        missing=true;
        assertNull(BluegillFeint.plan(pond,HOME,HOME,hand));
        assertEquals(0,reads);
        missing=false;
        for(var obstacle:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.GRAVEL.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,4)}) {
            next=obstacle;
            assertNull(BluegillFeint.plan(pond,HOME,HOME,hand));
        }
    }

    @Test void nestSearchStopsAtTheChunkEdgeBeforeScanningDown() {
        missing=true;
        assertNull(Bluegill.bedSpot(pond,16,64,8));
        assertNull(Bluegill.bedSpot(pond,17,65,10));
        assertEquals(0,reads);
    }

    @Test void aSeatedAnglerCanWatchUnlessTheHullCoversTheDart() {
        var plan=BluegillFeint.plan(pond,HOME,HOME,HOME.add(2,1,0));
        assertNotNull(plan);
        int planned=reads;
        assertTrue(plan.loaded(pond));
        missing=true;
        assertFalse(plan.loaded(pond));
        assertEquals(planned,reads);
        var hull=new net.minecraft.world.phys.AABB(16.5,64.6,8,17.8,65.2,9);
        assertFalse(plan.clearOf(hull,HOME));
        assertTrue(plan.clearOf(hull.move(0,1,0),HOME));
        assertTrue(plan.clearOf(hull.move(.3,0,0),HOME));
        assertTrue(plan.clearOf(hull.move(0,0,1),HOME));
        assertFalse(plan.clearOf(hull.move(-1.6,0,0),HOME));
    }
}
