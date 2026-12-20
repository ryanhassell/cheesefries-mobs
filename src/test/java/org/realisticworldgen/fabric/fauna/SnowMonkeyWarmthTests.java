package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.HuddleGoal;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.SnowMonkeyWarmthGoal.*;

class SnowMonkeyWarmthTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // Two actual goals. Supply positions, weather and movement without a world or server.
    private static final class Actor implements Member {
        final SnowMonkeyWarmthGoal goal=new SnowMonkeyWarmthGoal(this);
        Actor other;
        long time;
        Vec3 feet=Vec3.ZERO,target;
        int facing,poses;
        boolean young,safe=true,clear=true,sitting,moving;
        float chill=SnowMonkey.chill(-4,true);
        public long now() {return time;}
        public Vec3 pos() {return feet;}
        public boolean young() {return young;}
        public boolean ready(float cold,boolean seated) {return safe&&sitting==seated&&chill>=cold;}
        public SnowMonkeyWarmthGoal nearest(SnowMonkeyWarmthGoal requester) {
            return other!=null&&requester.eligible(other.goal)?other.goal:null;
        }
        public boolean clear(Vec3 target) {return clear;}
        public void face(int yaw) {facing=yaw;}
        public boolean settled(int yaw) {return !moving&&facing==yaw;}
        public void approach(Vec3 at) {target=at;}
        public void halt() {target=null;}
        public void pose(boolean on) {assertNotEquals(sitting,on);sitting=on;poses++;}
    }

    private static final class Pair {
        final Actor big=new Actor(),kid=new Actor();
        Pair() {
            big.other=kid;
            kid.other=big;
            kid.young=true;
            kid.feet=slot(big.feet,0);
        }
        void time(long t) {big.time=kid.time=t;}
        void join() {
            assertTrue(big.goal.canUse());
            big.goal.start();
            assertTrue(kid.goal.canUse());
            kid.goal.start();
        }
        void seated() {
            join();
            big.goal.tick();
            kid.goal.tick();
            assertTrue(big.sitting&&kid.sitting);
        }
        void stopped() {
            assertFalse(big.goal.canContinueToUse());
            assertFalse(kid.goal.canContinueToUse());
            big.goal.stop();
            kid.goal.stop();
            assertFalse(big.sitting||kid.sitting);
        }
    }

    @Test void onlyTwoFreeNearbyOppositeAgesCanClaimEachOther() {
        var p=new Pair();
        p.big.other=null;
        assertFalse(p.big.goal.canUse());
        for(int i=0;i<5;i++) {
            var pair=new Pair();
            switch(i) {
                case 0 -> pair.kid.young=false;
                case 1 -> pair.big.young=true;
                case 2 -> pair.kid.feet=new Vec3(RANGE+.01,0,0);
                case 3 -> pair.kid.feet=new Vec3(1,.125,0);
                case 4 -> pair.big.sitting=true; // existing troop huddle
            }
            assertFalse(pair.big.goal.canUse());
            assertFalse(pair.kid.goal.canUse());
        }
        p=new Pair();
        assertTrue(p.kid.goal.canUse());
        p.kid.goal.start();
        var stranger=new Actor();
        stranger.other=p.kid;
        assertFalse(stranger.goal.canUse());
        stranger.young=true;
        stranger.other=p.big;
        assertFalse(stranger.goal.canUse());
        assertTrue(p.big.goal.canUse());
        p.big.goal.start();
        p.big.goal.tick();
        p.kid.goal.tick();
        assertTrue(p.kid.sitting&&p.big.sitting);
        assertTrue(p.big.goal.getFlags().contains(Goal.Flag.MOVE));
        assertTrue(p.kid.goal.getFlags().contains(Goal.Flag.LOOK));
    }

    @Test void allFourApproachesRequireArrivalFacingAndStillness() {
        for(int yaw:new int[]{0,90,-90,180}) {
            var p=new Pair();
            p.kid.feet=slot(Vec3.ZERO,yaw).scale(4);
            p.join();
            p.big.goal.tick();
            p.kid.goal.tick();
            assertEquals(yaw,p.big.facing);
            assertEquals(slot(p.big.feet,yaw),p.kid.target);
            assertNull(p.big.target);
            assertFalse(p.kid.sitting||p.big.sitting);
            p.kid.feet=p.kid.target;
            double separation=Math.max(Math.abs(p.kid.feet.x),Math.abs(p.kid.feet.z));
            assertTrue(separation-DRIFT>SnowMonkey.WIDTH*(1+SnowMonkey.BABY_SCALE)/2);
            p.big.moving=true;
            p.kid.goal.tick();
            assertFalse(p.kid.sitting||p.big.sitting);
            p.big.moving=false;
            p.kid.moving=true;
            p.kid.goal.tick();
            assertFalse(p.kid.sitting||p.big.sitting);
            p.kid.moving=false;
            p.kid.goal.tick();
            assertEquals(yaw,p.kid.facing);
            assertTrue(p.kid.sitting&&p.big.sitting);
        }
    }

    @Test void dayWarmthAndDangerVetoEachSideAndBreakAnActivePair() {
        for(boolean young:new boolean[]{false,true}) for(int reason=0;reason<4;reason++) {
            var p=new Pair();
            Actor a=young?p.kid:p.big,b=a.other;
            switch(reason) {
                case 0 -> a.safe=false;
                case 1 -> a.chill=SnowMonkey.chill(-15,false);
                case 2 -> a.chill=HuddleGoal.HOLD-.001F;
                case 3 -> a.young=!a.young;
            }
            assertFalse(a.goal.canUse());
            assertFalse(b.goal.canUse());
            var q=new Pair();
            q.seated();
            Actor changed=young?q.kid:q.big;
            changed.safe=a.safe;
            changed.chill=a.chill;
            changed.young=a.young;
            changed.other.goal.tick();
            q.stopped();
            assertEquals(2,q.kid.poses);
            assertEquals(2,q.big.poses);
        }
    }

    @Test void eachAlarmOrPreemptionReleasesBothOnceWithSharedCooldown() {
        for(boolean young:new boolean[]{false,true}) {
            var p=new Pair();
            p.seated();
            p.time(48);
            var alarmed=young?p.kid:p.big;
            alarmed.goal.interrupt();
            assertFalse(p.big.sitting||p.kid.sitting);
            p.time(53);
            p.stopped();
            assertEquals(2,p.big.poses);
            assertEquals(2,p.kid.poses);
            p.time(48+COOLDOWN-1);
            assertFalse(p.big.goal.canUse());
            assertFalse(p.kid.goal.canUse());
            p.time(48+COOLDOWN);
            p.seated();
            alarmed.goal.stop();
            assertFalse(p.big.sitting||p.kid.sitting);
            p.stopped();
        }
    }

    @Test void aColdStartCanHoldThroughSlightWarmingButEndsOnTime() {
        var p=new Pair();
        p.kid.chill=HuddleGoal.START-.001F;
        assertFalse(p.big.goal.canUse());
        p.time(20);
        p.kid.chill=p.big.chill=HuddleGoal.START;
        p.seated();
        p.kid.chill=p.big.chill=HuddleGoal.HOLD;
        p.time(20+REST-1);
        assertTrue(p.big.goal.canContinueToUse()&&p.kid.goal.canContinueToUse());
        p.time(20+REST);
        p.stopped();
        p.time(20+REST+COOLDOWN-1);
        p.kid.chill=p.big.chill=HuddleGoal.START;
        assertFalse(p.big.goal.canUse());
        assertFalse(p.kid.goal.canUse());
    }

    @Test void stalledOrBlockedApproachNeverShowsAPoseAndRetriesSooner() {
        for(int reason=0;reason<4;reason++) {
            var p=new Pair();
            p.kid.feet=new Vec3(2,0,0);
            if(reason==0) {
                assertTrue(p.big.goal.canUse());
                p.big.goal.start();
                p.time(JOIN);
                p.big.goal.tick();
            } else {
                p.join();
                if(reason==1) p.time(APPROACH);
                if(reason==2) p.kid.clear=false;
                if(reason==3) p.big.safe=false;
                p.kid.goal.tick();
            }
            p.stopped();
            assertEquals(0,p.kid.poses+p.big.poses);
            p.big.safe=p.kid.clear=true;
            p.time(p.big.time+RETRY-1);
            assertFalse(p.kid.goal.canUse()||p.big.goal.canUse());
            p.time(p.big.time+1);
            p.join();
        }
    }

    @Test void vanillaGroundInputMakesItThroughTheLastFractionOfABlockBeforeTimeout() {
        // Flat snow, already facing the slot. MoveControl sets speed AND forward input.
        // LivingEntity damps input, moves, then keeps 0.91 times the block friction.
        for(double distance:new double[]{.035,.12,.5,1.5,3.35}) {
            var p=new Pair();
            var seat=p.kid.feet;
            p.kid.feet=seat.add(distance,0,0);
            p.join();
            double velocity=0;
            for(int tick=0;tick<APPROACH-8&&!p.kid.sitting;tick++) {
                p.time(tick);
                p.big.goal.tick();
                p.kid.goal.tick();
                if(Math.abs(velocity)<.003) velocity=0;
                if(p.kid.target!=null) {
                    var remaining=p.kid.target.x-p.kid.feet.x;
                    var speed=SnowMonkey.MOVEMENT_SPEED*pace(Math.abs(remaining));
                    velocity+=Math.copySign(.98*speed*speed,remaining);
                }
                p.kid.feet=p.kid.feet.add(velocity,0,0);
                velocity*=.91*.6;
                p.kid.moving=Math.abs(velocity)>=.01;
            }
            assertTrue(p.kid.sitting&&p.big.sitting,"start "+distance+" remaining "+p.kid.feet.distanceTo(seat));
            assertTrue(p.kid.feet.distanceTo(seat)<=DRIFT);
        }
    }

    @Test void aNudgeCannotTurnIntoAnotherChase() {
        var p=new Pair();
        p.seated();
        p.kid.feet=p.kid.feet.add(DRIFT+.001,0,0);
        p.big.goal.tick();
        p.stopped();
        assertNull(p.kid.target);
    }

    @Test void allStepsNeedLoadedDrySupportAndHeadroomAcrossTheYoungstersWidth() {
        var cells=new HashMap<BlockPos,Block>();
        var unloaded=new HashSet<BlockPos>();
        var level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(obj,method,args)->{
                    BlockPos p=(BlockPos)args[0];
                    if(method.getName().equals("hasChunkAt")) return !unloaded.contains(p);
                    assertFalse(unloaded.contains(p),"read in unloaded chunk");
                    var state=cells.getOrDefault(p,p.getY()<64?Blocks.SNOW_BLOCK:Blocks.AIR).defaultBlockState();
                    return switch(method.getName()) {
                        case "getBlockState" -> state;
                        case "getFluidState" -> state.getFluidState();
                        default -> throw new AssertionError(method);
                    };
                });
        Vec3 from=new Vec3(3.5,64,.89),to=new Vec3(.5,64,.89);
        BlockPos edge=new BlockPos(2,64,1);
        assertTrue(lane(level,from,to));
        cells.put(edge,Blocks.SNOW);
        assertTrue(lane(level,from,to));
        for(var hazard:new Block[]{Blocks.POWDER_SNOW,Blocks.WATER,Blocks.LAVA,Blocks.STONE,
                Blocks.FIRE,Blocks.SOUL_FIRE,Blocks.SWEET_BERRY_BUSH,Blocks.WITHER_ROSE}) {
            cells.put(edge,hazard);
            assertFalse(lane(level,from,to),hazard.toString());
        }
        cells.clear();
        for(var under:new Block[]{Blocks.AIR,Blocks.MAGMA_BLOCK,Blocks.CACTUS,Blocks.CAMPFIRE,Blocks.WATER}) {
            cells.put(edge.below(),under);
            assertFalse(lane(level,from,to),under.toString());
        }
        cells.clear();
        unloaded.add(edge);
        assertFalse(lane(level,from,to));
    }
}
