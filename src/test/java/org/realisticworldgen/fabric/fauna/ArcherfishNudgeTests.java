package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArcherfishNudgeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 feet=new Vec3(8.5,20.44,15.5),tip=feet.add(0,.31,3.5);
    private final BlockPos site=BlockPos.containing(feet);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int missing=-1,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[1]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getZ()>>4);
                    reads++;
                    yield blocks.getOrDefault(p,(p.getY()>20?Blocks.AIR:Blocks.WATER).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    @Test void ordinaryShotFallsBackToPracticeForStockOrProtectedTrees() {
        var goal=new Shot();
        assertFalse(goal.canUse());
        goal.time=30;
        goal.stocked=true;
        assertFalse(goal.canUse());
        goal.stocked=false;
        goal.allowed=false;
        goal.time+=20;
        assertFalse(goal.canUse());
        goal.allowed=true;
        goal.time+=20;
        assertTrue(goal.canUse());
    }

    @Test void successfulShotKeepsBothRests() {
        var goal=new Shot();
        assertFalse(goal.canUse());
        goal.time=30;
        assertTrue(goal.canUse());
        goal.start();
        while(goal.aimLeft()>0) {goal.time++;goal.tick();}
        long shot=goal.time;
        int cooldown=goal.cooldownLeft();
        assertTrue(cooldown>=400&&cooldown<=800);
        for(int i=0;i<SpitGoal.SPIT_SHOW;i++) {goal.time++;goal.tick();}
        assertFalse(goal.canContinueToUse());
        goal.stop();
        goal.time=shot+cooldown-1;
        assertFalse(goal.canUse());
        assertEquals(1,goal.looks());
        goal.time=shot+2380;
        assertFalse(goal.canUse());
        goal.time=shot+2400;
        assertTrue(goal.canUse());
    }

    @Test void unsuccessfulBreakKeepsNormalRestWithoutClaimingAPlant() {
        var goal=new Shot();
        goal.broke=false;
        assertFalse(goal.canUse());
        goal.time=30;
        assertTrue(goal.canUse());
        goal.start();
        while(goal.canContinueToUse()) {goal.time++;goal.tick();}
        goal.stop();
        assertFalse(goal.nudge.canUse());
        int remaining=goal.cooldownLeft();
        assertTrue(remaining>=ArcherfishTargets.REST_MIN-SpitGoal.SPIT_SHOW);
        goal.time+=remaining;
        assertTrue(goal.canUse());
    }

    private static final class Shot extends SpitGoal {
        final RandomSource rng=RandomSource.create(4123);
        boolean stocked,allowed=true,broke=true;
        long time;
        Shot() {super(null);}
        @Override protected boolean stocked() {return stocked;}
        @Override protected boolean griefing() {return allowed;}
        @Override protected boolean serverSide() {return true;}
        @Override protected RandomSource random() {return rng;}
        @Override protected long now() {return time;}
        @Override protected double surfaceY() {return 20.89;}
        @Override protected double fishY() {return 20.44;}
        @Override protected void hold(Vec3 at) {}
        @Override protected void phase(Archerfish.Phase phase) {}
        @Override protected boolean fire(ArcherfishTargets.Choice c) {return broke;}
        @Override protected ArcherfishTargets.Choice look(double surface,boolean ready) {
            var plant=new BlockPos(8,22,17);
            return ready?new ArcherfishTargets.Choice(ArcherfishTargets.Kind.PROPAGULE,plant,null,Vec3.atCenterOf(plant)):null;
        }
    }

    @Test void refusesOwnedMergedAndUnrelatedItems() {
        var sprig=Items.MANGROVE_PROPAGULE;
        assertTrue(ArcherfishNudge.loose(sprig,1,false));
        assertFalse(ArcherfishNudge.loose(sprig,1,true));
        assertFalse(ArcherfishNudge.loose(Items.KELP,1,false));
        assertFalse(ArcherfishNudge.loose(sprig,2,false));
    }

    @Test void waitsThroughSubmergedBlockBoundaries() {
        assertFalse(ArcherfishNudge.floating(sea,tip.add(0,-.91,0)));
        assertFalse(ArcherfishNudge.floating(sea,tip.add(0,-.32,0)));
        assertTrue(ArcherfishNudge.floating(sea,tip));
        assertFalse(ArcherfishNudge.floating(sea,tip.add(0,.4,0)));
    }

    @Test void turnsAndApproachesOnTheSurfaceBeforeOneShortTap() {
        for(int start:new int[]{-90,0,90,180}) {
            Vec3 pos=feet,velocity=Vec3.ZERO;
            float yaw=start;
            int ticks=0;
            while(true) {
                assertTrue(++ticks<=65);
                var step=ArcherfishNudge.plan(sea,pos,velocity,yaw,tip);
                assertNotNull(step);
                assertTrue(step.velocity().length()<=.085001);
                assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(step.yaw()-yaw))<=26.001);
                if(step.push()!=null) {
                    assertTrue(tip.subtract(pos).horizontalDistance()<=.4);
                    assertEquals(.04,step.push().z,.001);
                    assertEquals(0,step.push().y);
                    break;
                }
                yaw=step.yaw();
                pos=pos.add(step.velocity());
                velocity=step.velocity().scale(.9).add(0,Archerfish.pull(pos.y,20+8D/9),0);
            }
        }
    }

    @Test void noReachThroughARootOrUnderALid() {
        for(var barrier:new BlockPos[]{site.south(2),site.south(2).above()}) {
            blocks.put(barrier,Blocks.MANGROVE_ROOTS.defaultBlockState());
            assertNull(ArcherfishNudge.plan(sea,feet,Vec3.ZERO,0,tip));
            blocks.clear();
        }
        var near=tip.add(0,-.2,-.32);
        blocks.put(BlockPos.containing(tip).south(),Blocks.STONE.defaultBlockState());
        assertNull(ArcherfishNudge.plan(sea,near,Vec3.ZERO,0,tip));
    }

    @Test void unloadedWaterCancelsBeforeCrossing() {
        missing=1;
        assertNull(ArcherfishNudge.plan(sea,feet,Vec3.ZERO,0,tip));
        assertEquals(0,reads);
        missing=0;
        assertNull(ArcherfishNudge.plan(sea,feet,Vec3.ZERO,0,tip));
    }

    @Test void noContactWithASinkingOrAirborneSprig() {
        for(var item:new Vec3[]{tip.add(0,-.35,0),tip.add(0,.26,0),tip.add(0,0,1)})
            assertNull(ArcherfishNudge.plan(sea,feet,Vec3.ZERO,0,item));
        assertNull(ArcherfishNudge.plan(sea,feet,new Vec3(.2,0,0),0,tip));
    }

    @Test void doesNotNudgeUntilFacingTheItem() {
        var near=tip.add(0,-.2,-.32);
        assertNull(ArcherfishNudge.plan(sea,near,Vec3.ZERO,180,tip).push());
        assertNotNull(ArcherfishNudge.plan(sea,near,Vec3.ZERO,0,tip).push());
    }
}
