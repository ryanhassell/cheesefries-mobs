package org.realisticworldgen.fabric;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SwimControl;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.RiverOtterPlayGoal.*;

class RiverOtterPlayTests {
    @BeforeAll static void setup() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 A=new Vec3(15.7,64.56,-.5),P=A.add(1.75,.17,0);

    @Test void requiresRealSeparationAndACommonWaterLayer() {
        assertTrue(Course.near(A,P));
        assertFalse(Course.near(A,A.add(1.49,0,0)));
        assertFalse(Course.near(A,A.add(2.41,0,0)));
        assertFalse(Course.near(A,P.add(0,.35,0)));
        var lane=Course.of(A,P);
        assertFalse(lane.together(A,P.add(-.7,0,0)));
        assertFalse(lane.together(A,P.add(0,0,1.1)));
        assertFalse(lane.together(A,P.add(0,.35,0)));
        assertFalse(lane.together(A.add(0,0,RUN+.1),P.add(0,0,RUN+.1)));
    }

    @Test void noShortcutsAcrossBanksIncludingTheFarSideOfAChunkEdge() {
        var lane=Course.of(A,P);
        var seen=new HashSet<BlockPos>();
        assertTrue(lane.clear(cell->seen.add(cell.immutable())));
        assertTrue(seen.contains(BlockPos.containing(P)));
        assertTrue(seen.contains(BlockPos.containing(A.add(-.4,0,RUN))));
        assertTrue(seen.contains(BlockPos.containing(P.add(.4,0,RUN))));
        assertTrue(seen.size()<=48);
        for(var blocked:seen) assertFalse(lane.clear(cell->!cell.equals(blocked)));
    }

    @Test void expiresAnUnansweredInvitationOrEitherStoppedPartner() {
        assertTrue(remaining(111,100,-1,0,110)>0);
        assertEquals(0,remaining(112,100,-1,0,111));
        assertEquals(0,remaining(110,100,-1,0,105));
        assertEquals(0,remaining(132,100,116,128,131));
        assertEquals(0,remaining(132,100,116,131,128));
        assertEquals(32,remaining(132,100,116,131,132));
        assertEquals(1,remaining(163,100,116,162,163));
        assertEquals(0,remaining(164,100,116,163,164));
        assertEquals(112+RETRY,nextPlay(112,-1));
        assertEquals(110+RETRY,nextPlay(110,116));
        assertEquals(132+COOLDOWN,nextPlay(132,116));
        assertEquals(164+COOLDOWN,nextPlay(164,116));
    }

    @Test void reserveEnoughBreathForTheEntireSwim() {
        int need=TURN+ACCEPT+RiverOtter.PLAY_TICKS;
        assertTrue(airFor(RiverOtter.MAX_AIR,-1,0,need));
        assertFalse(airFor(RiverOtter.MAX_AIR/2+need-1,-1,0,need));
        assertFalse(airFor(RiverOtter.MAX_AIR,600-need,600,need));
        assertTrue(airFor(RiverOtter.MAX_AIR,600-need-1,600,need));
    }

    @Test void bothFollowShallowArcsAndCoastToAStopWithinTheCheckedWater() {
        for(int i=0;i<16;i++) for(double gap:new double[]{MIN,MAX}) {
            double angle=i*Math.PI/8;
            Vec3 small=A.add(gap*Math.cos(angle),.15,gap*Math.sin(angle));
            var lane=Course.of(A,small);
            var a=new Swimmer(A,false);
            var p=new Swimmer(small,true);
            double bend=0;
            for(int t=0;t<RiverOtter.PLAY_TICKS+30;t++) {
                a.step(lane,t);
                p.step(lane,t);
                assertTrue(lane.together(a.pos,p.pos),"lost side-by-side formation");
                bend=Math.max(bend,gap-p.pos.subtract(a.pos).dot(lane.left()));
            }
            assertTrue(bend>.075&&bend<.35,"inward arc "+bend);
            assertTrue(A.distanceTo(a.pos)>2&&A.distanceTo(a.pos)<RUN);
            assertTrue(small.distanceTo(p.pos)>2&&small.distanceTo(p.pos)<RUN);
            assertTrue(a.v.length()<.002&&p.v.length()<.002);
        }
    }

    // Open water after the turn. SwimControl gives unit forward input and applies drag after the move.
    private static final class Swimmer {
        Vec3 pos,v=Vec3.ZERO;
        final boolean pup;
        Swimmer(Vec3 pos,boolean pup) {this.pos=pos;this.pup=pup;}
        void step(Course lane,int t) {
            var aim=lane.aim(pos,pup,t).subtract(pos);
            assertTrue(aim.length()>SwimControl.ARRIVED);
            var next=v.add(aim.normalize().scale(pace(t)*.27*SwimControl.factor(RiverOtter.SWIM_TOP,.27)));
            assertTrue(next.length()<.11);
            pos=pos.add(next);
            v=next.scale(SwimControl.DRAG);
        }
    }
}
