package org.realisticworldgen.fabric;

import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.WhaleCalfGoal.Swimmer;
import org.realisticworldgen.fabric.mob.BlowGoal;
import org.realisticworldgen.fabric.mob.LungeGoal;
import static org.junit.jupiter.api.Assertions.*;

class WhaleCalfStrokeTests {
    private static final Vec3 AXIS=new Vec3(0,0,1);
    private static final Vec3 PACE=AXIS.scale(.13);
    private static final Vec3 SIDE=new Vec3(WhaleCalfGoal.FLANK,.8,-WhaleCalfGoal.TRAIL);
    private static Swimmer swim(boolean calf,Vec3 position,Vec3 drift) {
        return new Swimmer(position,AXIS,drift,0,calf,true,Whale.Work.CRUISE,
                BlowGoal.Breath.DOWN,false,LungeGoal.Phase.NONE);
    }
    private final Swimmer parent=swim(false,Vec3.ZERO,PACE);
    private final Swimmer young=swim(true,SIDE,PACE);
    private final WhaleCalfStroke link=new WhaleCalfStroke();

    private void acquire(Swimmer calf,int start) {
        for(int i=0;i<16;i++) {
            link.observe(start+i,17,calf,parent);
            assertEquals(i<15?-1:17,link.guide(start+i));
        }
    }

    @Test void eitherShoulderRequiresSixteenUnbrokenOrders() {
        acquire(young,0);
        link.clear();
        assertEquals(-1,link.guide(15));
        acquire(swim(true,SIDE.multiply(-1,1,1),PACE),16);
        assertEquals(-1,link.guide(32));
        acquire(young,33);
        link.observe(49,18,young,parent);
        assertEquals(-1,link.guide(49));
    }

    @Test void trailingCrossingAndStationaryCalvesKeepTheirOwnStroke() {
        for(var other:new Swimmer[]{swim(false,SIDE,PACE),swim(true,SIDE.add(0,0,-2),PACE),
                swim(true,SIDE.add(-1,0,0),PACE),swim(true,SIDE.add(0,1.1,0),PACE),
                swim(true,SIDE,Vec3.ZERO),swim(true,SIDE,PACE.add(.04,0,0))}) {
            for(int i=0;i<40;i++)link.observe(i,18,other,parent);
            assertEquals(-1,link.guide(39));
        }
    }

    @Test void eitherSwimmerCanInterruptWithoutAStaleBeat() {
        int now=0;
        for(boolean calf:new boolean[]{true,false})for(var action:Whale.Work.values()) {
            acquire(young,now);
            now+=16;
            var changed=new Swimmer(calf?SIDE:Vec3.ZERO,AXIS,PACE,0,calf,true,action,
                    BlowGoal.Breath.DOWN,action==Whale.Work.CRUISE,LungeGoal.Phase.NONE);
            link.observe(now,17,calf?changed:young,calf?parent:changed);
            assertEquals(-1,link.guide(now++));
        }
    }

    @Test void alarmTurnAndHuntTakePriorityEvenBeforeTheWorkByteChanges() {
        for(int i=0;i<3;i++) {
            acquire(young,20*i);
            var guide=new Swimmer(Vec3.ZERO,AXIS,PACE,i==0?.04:0,false,i!=1,Whale.Work.CRUISE,
                    BlowGoal.Breath.DOWN,false,i==2?LungeGoal.Phase.LUNGE:LungeGoal.Phase.NONE);
            link.observe(20*i+16,17,young,guide);
            assertEquals(-1,link.guide(20*i+16));
        }
    }

    @Test void aFullTurnAndAnExactMatchBothSettleAtZero() {
        var guide=UUID.fromString("00000500-0000-4567-89ab-cdef01234567");
        var child=UUID.fromString("f6411200-0000-4567-89ab-cdef01234567");
        var adult=Whale.Swim.motion();
        var calf=Whale.Swim.motion();
        adult.effort=calf.effort=.6F;
        // Two samples of the same pair with the parent ticking first.
        // The first phase gap is -360 degrees. After separating, the pair meets at +0.
        adult.stroke=calf.stroke=.692199945F;
        link.match(calf,child,adult,guide,0);
        assertEquals(.692199945F,calf.stroke);
        link.release(calf);
        adult.stroke=24.078187943F;
        calf.stroke=17.795001984F;
        link.match(calf,child,adult,guide,0);
        assertEquals(17.795001984F,calf.stroke);
    }
}
