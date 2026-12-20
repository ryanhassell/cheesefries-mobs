package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.WhaleSharkShelter.*;

public class WhaleSharkShelterTests {
    // Exercise the real visitor goal and selector with a moving target. A submerged
    // AbstractFish gets +.005 in FishMoveControl, then moves, takes drag and sinks.
    private static final class Swim implements Pair {
        final GoalSelector goals=new GoalSelector();
        final WhaleSharkShelter shelter;
        Vec3 host=Vec3.ZERO,fish,velocity=Vec3.ZERO;
        float yaw,heading;
        boolean safe=true,clear=true;
        int starts,moves,hostAge,fishAge;
        final double speed;
        Swim(int side,double speed) {
            this.speed=speed;
            fish=new Vec3(2*side,-1.3,-.32);
            yaw=-side*75;
            shelter=new WhaleSharkShelter(this);
            shelter.attach();
        }
        public GoalSelector goals() {return goals;}
        public Vec3 center() {return fish;}
        public Vec3 shark() {return host;}
        public float heading() {return heading;}
        public Vec3 drift() {return Vec3.directionFromRotation(0,heading).scale(speed*.9);}
        public boolean safe(boolean started) {return safe&&inStep(hostAge,fishAge,started);}
        public boolean clear(Vec3 to) {return clear;}
        public void begin() {starts++;}
        public void swim(Vec3 desired) {
            float facing=(float)(Mth.atan2(desired.z,desired.x)*Mth.RAD_TO_DEG)-90;
            yaw=Mth.approachDegrees(yaw,facing,14);
            velocity=steer(velocity,desired,facing-yaw);
            moves++;
        }
        void pass() {
            hostAge++;
            host=host.add(drift().scale(1/.9));
            if(!shelter.valid()) shelter.detach();
        }
        void swimTick() {
            fishAge++;
            if((fishAge&1)==1) goals.tick();else goals.tickRunningGoals(true);
            velocity=velocity.add(0,.005,0);
            fish=fish.add(velocity);
            velocity=velocity.scale(.9).add(0,-.005,0);
        }
        void step(boolean first) {
            if(first) pass();
            swimTick();
            if(!first) pass();
        }
    }

    /** Positions relative to the collision floor, also used by the articulated mesh check. */
    public static List<Vec3> route(int side,double speed,boolean first) {
        var s=new Swim(side,speed);
        var track=new ArrayList<Vec3>();
        int close=0;
        while(s.hostAge<200&&!s.goals.getAvailableGoals().isEmpty()) {
            var before=s.fish;
            s.step(first);
            var relative=s.fish.subtract(s.host);
            track.add(relative);
            assertTrue(s.fish.distanceTo(before)<=.111,"swim without jumps");
            assertTrue(side*relative.x>0&&relative.y<-.64,"below and on the same side");
            if(Math.abs(relative.x)<.8&&Math.abs(relative.z)<1.1) close++;
        }
        assertEquals(1,s.starts);
        assertTrue(close>=RIDE-4,"time beneath the trunk "+close);
        assertTrue(track.getLast().x*side>2.12,"clear of the flank before release "+track.getLast());
        assertTrue(s.goals.getAvailableGoals().isEmpty(),"temporary goal removed");
        return track;
    }

    @Test void catchCruiseAndPeelAwayOnBothFlanks() {
        for(int side:new int[]{-1,1}) for(boolean first:new boolean[]{false,true})
            for(double speed:new double[]{.025,.05,.066,.08}) route(side,speed,first);
    }

    @Test void aBendingCruiseKeepsTheVisitorOnTheSameSide() {
        for(int side:new int[]{1,-1}) for(int turn:new int[]{1,-1}) {
            var s=new Swim(side,.066);
            int close=0;
            while(s.hostAge<200&&!s.goals.getAvailableGoals().isEmpty()) {
                if(s.hostAge>20&&s.hostAge<96) s.heading+=turn*1.2F;
                float facing=s.yaw;
                s.step(side>0);
                var relative=s.fish.subtract(s.host);
                double flank=side*across(relative,s.heading);
                assertTrue(flank>0&&relative.y<-.64,"no crossing on a bend");
                assertTrue(Mth.degreesDifferenceAbs(facing,s.yaw)<14.001F,"bounded turn");
                if(flank<.8) close++;
            }
            assertTrue(close>=RIDE-4,"time in shelter "+close);
            assertTrue(side*across(s.fish.subtract(s.host),s.heading)>2.1,"turn out on the near side");
        }
    }

    @Test void onlyAdmitFishAlreadyBelowTheNearFin() {
        for(int yaw=0;yaw<360;yaw+=15) {
            var f=Vec3.directionFromRotation(0,yaw);
            var flank=new Vec3(f.z,-1,-f.x);
            assertTrue(entry(flank,yaw));
            assertFalse(entry(flank.add(0,.45,0),yaw));
            assertFalse(entry(flank.add(f.scale(2)),yaw));
            assertFalse(entry(flank.add(f.scale(-2)),yaw));
            assertFalse(entry(flank.scale(3),yaw));
        }
    }

    @Test void priorityTwoAvoidancePreemptsWithoutTakingBackTheFish() {
        var s=new Swim(1,.066);
        for(int i=0;i<50;i++) s.step(true);
        var avoid=new Goal() {
            {setFlags(EnumSet.of(Flag.MOVE));}
            public boolean canUse() {return true;}
        };
        s.goals.addGoal(2,avoid);
        int moves=s.moves;
        for(int i=0;i<5;i++) s.step(false);
        assertEquals(moves,s.moves);
        assertEquals(1,s.goals.getAvailableGoals().size());
        assertSame(avoid,s.goals.getAvailableGoals().iterator().next().getGoal());
        assertTrue(s.goals.getAvailableGoals().iterator().next().isRunning());
    }

    @Test void obstructionOrLostPartnerInterruptsAllThreeStages() {
        for(int when:new int[]{0,9,55,120}) for(boolean obstacle:new boolean[]{true,false}) {
            var s=new Swim(-1,.066);
            for(int i=0;i<when;i++) s.step(true);
            assertTrue(s.shelter.valid(),"still visiting at "+when);
            int moves=s.moves;
            if(obstacle) s.clear=false;else s.safe=false;
            for(int i=0;i<6;i++) s.step(false);
            assertEquals(moves,s.moves);
            assertTrue(s.goals.getAvailableGoals().isEmpty());
        }
    }

    @Test void neitherTickOrderWaitsForAFrozenPartner() {
        for(boolean freezeHost:new boolean[]{false,true}) {
            var s=new Swim(1,.066);
            for(int i=0;i<20;i++) s.step(false);
            for(int i=0;i<6;i++) {if(freezeHost) s.swimTick();else s.pass();}
            assertFalse(s.shelter.valid());
            s.pass();
            assertTrue(s.goals.getAvailableGoals().isEmpty());
        }
        assertFalse(inStep(5,5,false));
    }
}
