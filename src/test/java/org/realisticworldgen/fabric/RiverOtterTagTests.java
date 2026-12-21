package org.realisticworldgen.fabric;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SwimControl;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.RiverOtterPlayGoal.*;

class RiverOtterTagTests {
    @BeforeAll static void setup() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 at=new Vec3(15.75,60.7,-.25);
    private final Course route=Course.of(at,at.add(1.75,0,0));
    private final RiverOtterTag tag=RiverOtterTag.of(route);

    @Test void rolesAlternateAndEndWithARealRest() {
        assertEquals(240,RiverOtterTag.TICKS);
        for(int i=0;i<240;i++) {
            assertEquals(i/60%2==0,RiverOtterTag.chasing(true,i));
            assertNotEquals(RiverOtterTag.chasing(true,i),RiverOtterTag.chasing(false,i));
        }
        assertEquals(2100,nextPlay(300,60,true));
        assertEquals(2100,nextPlay(300,300,true));
        assertEquals(300+RETRY,nextPlay(300,301,true));
        assertEquals(300+RETRY,nextPlay(300,-1,true));
    }

    @Test void pausedPartnersAndExpiredSessionsCannotResume() {
        int ticks=RiverOtterTag.TICKS;
        assertEquals(ticks,remaining(120,100,120,119,120,ticks));
        assertEquals(1,remaining(359,100,120,358,359,ticks));
        assertEquals(0,remaining(360,100,120,359,359,ticks));
        assertEquals(0,remaining(200,100,120,196,200,ticks));
        assertEquals(0,remaining(200,100,120,200,196,ticks));
        assertEquals(0,remaining(113,100,-1,0,113,ticks));
        int need=ACCEPT+TURN+ticks;
        assertFalse(airFor(RiverOtter.MAX_AIR/2+need-1,-1,0,need));
        assertFalse(airFor(RiverOtter.MAX_AIR,600-need,600,need));
        assertTrue(airFor(RiverOtter.MAX_AIR,600-need-1,600,need));
    }

    @Test void everyColumnOfTheTurnMustBeOpenIncludingAcrossChunkEdges() {
        var cells=new HashSet<BlockPos>();
        assertTrue(route.clear(tag.pool(),p->cells.add(p.immutable())));
        assertTrue(cells.size()<=100&&cells.size()>=49);
        assertTrue(cells.stream().anyMatch(p->p.getX()>=16));
        assertTrue(cells.stream().anyMatch(p->p.getZ()<0));
        for(var blocked:cells) assertFalse(route.clear(tag.pool(),p->!blocked.equals(p)));
    }

    @Test void leavingTheRingOrCrowdingEndsPlay() {
        assertTrue(tag.together(at,route.pup()));
        assertFalse(tag.together(at.add(0,1,0),route.pup()));
        assertFalse(tag.together(at,route.pup().add(.5,0,0)));
        assertFalse(tag.together(at.add(.4,0,0),route.pup().add(-.4,0,0)));
        assertFalse(tag.together(at,tag.center().add(-3,0,0)));
    }

    @Test void fourPassingTurnsWithOrdinarySwimYawDragAndInertia() {
        for(int direction=0;direction<16;direction++) for(double gap:new double[]{1.50,1.75,2.40}) {
            double a=direction*Math.PI/8;
            var lane=Course.of(at,at.add(gap*Math.cos(a),0,gap*Math.sin(a)));
            var race=RiverOtterTag.of(lane);
            var inner=new Swimmer(lane.adult(),lane.yaw(),false);
            var outer=new Swimmer(lane.pup(),lane.yaw(),true);
            for(int tick=0;tick<240;tick++) {
                inner.step(race,tick);
                outer.step(race,tick);
                assertTrue(race.together(inner.pos,outer.pos),"separated at tick "+tick);
                assertTrue(inner.pos.distanceTo(outer.pos)>1.3);
                assertTrue(race.pool().contains(inner.pos)&&race.pool().contains(outer.pos));
                if(tick%60==30) {
                    Vec3 i=inner.pos.subtract(race.center()),o=outer.pos.subtract(race.center());
                    assertTrue((i.z*o.x-i.x*o.z)*(RiverOtterTag.chasing(true,tick)?1:-1)>.5);
                }
            }
            assertTrue(outer.v.length()<.03&&inner.v.length()<.03);
        }
    }

    @Test void residualDriftDuringAcceptanceDoesNotPushThePairTogether() {
        for(int i=0;i<12;i++) {
            var drift=Vec3.directionFromRotation(0,i*30).scale(.0119);
            var lane=Course.of(at,at.add(1.50,0,0));
            var race=RiverOtterTag.of(lane);
            var inner=new Swimmer(lane.adult(),lane.yaw(),false);
            var outer=new Swimmer(lane.pup(),lane.yaw(),true);
            for(int tick=0;tick<TURN;tick++) {
                inner.pos=inner.pos.add(drift);
                outer.pos=outer.pos.subtract(drift);
                drift=drift.scale(SwimControl.DRAG);
            }
            inner.v=drift;
            outer.v=drift.scale(-1);
            for(int tick=0;tick<240;tick++) {
                inner.step(race,tick);
                assertTrue(race.together(inner.pos,outer.pos),"before second pup moves");
                outer.step(race,tick);
                assertTrue(race.together(inner.pos,outer.pos),"after both pups move");
            }
        }
    }

    private static final class Swimmer {
        Vec3 pos,v=Vec3.ZERO;
        float yaw;
        final boolean outer;
        Swimmer(Vec3 pos,float yaw,boolean outer) {this.pos=pos;this.yaw=yaw;this.outer=outer;}
        void step(RiverOtterTag race,int tick) {
            var push=race.push(outer,tick,pos,v);
            if(push.length()>=1E-5) {
                float aim=(float)(Mth.atan2(push.z,push.x)*Mth.RAD_TO_DEG)-90;
                yaw=Mth.approachDegrees(yaw,aim,12);
                double force=RiverOtterTag.speed(push.length())*.27*SwimControl.factor(RiverOtter.SWIM_TOP,.27);
                v=v.add(Vec3.directionFromRotation(0,yaw).scale(force));
            }
            assertTrue(v.length()<.21);
            pos=pos.add(v);
            v=v.scale(SwimControl.DRAG);
        }
    }
}
