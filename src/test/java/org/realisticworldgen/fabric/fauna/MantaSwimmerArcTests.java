package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.SwimmerArc;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.PatrolWaterGoal.*;

class MantaSwimmerArcTests implements PatrolWaterGoal.World {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Patrol p=MantaRay.PATROL.curious(12,1,2,2400).stations((byte)0,1,0,0);
    private final BlockPos home=new BlockPos(8,60,8);
    private final Vec3 origin=Vec3.atCenterOf(home);
    private final UUID id=new UUID(13,177);
    private final Spots.Claims claims=new Spots.Claims();
    private Vec3 here=origin,diver=origin.add(8,0,0);
    private long time=100,hurt=Long.MIN_VALUE;
    private int turn=1,lookups,reads,missing=99;
    private boolean shallow,dry;
    public Sea sea() {return (x,y,z)->{
        reads++;
        return !dry&&(x>>4)!=missing&&y<64&&y>=(shallow?60:54);
    };}
    public Spots.Claims claims() {return claims;}
    public long now() {return time;}
    public Vec3 position() {return here;}
    public double height() {return MantaRay.TALL;}
    public Vec3 swimmerNear(double reach) {throw new AssertionError("duplicate player lookup");}
    public SwimmerArc.Observer observer() {return reach->{
        lookups++;
        return diver==null?null:new SwimmerArc(diver,turn,()->diver);
    };}
    public long hurtAt() {return hurt;}
    public Vec3 attacker() {return here.add(-3,0,0);}
    public boolean stationBlock(BlockPos pos) {return false;}

    private Run route() {return new Run(p,id,home,RandomSource.create(43));}
    private BlockPos cell(Vec3 v) {return BlockPos.containing(v.x,home.getY(),v.z);}
    private int count(Vec3 point) {return claims.holders(cell(point),p.kind(),null,time);}
    private void onRing(Vec3 point) {
        double r=point.distanceTo(diver);
        assertTrue(r>=4&&r<=6);
        assertEquals(1,count(point));
    }

    @Test void twoClaimedLegsAndAFullRestFromDeparture() {
        Run run=route();
        var first=run.tick(this).target();
        assertNull(run.legCell());
        assertFalse(run.circling());
        onRing(first);
        here=first;time+=80;
        int sampled=reads;
        var second=run.tick(this).target();
        assertTrue(run.circling());
        assertEquals(sampled,reads);
        onRing(second);
        assertEquals(1,count(first));
        assertNotEquals(cell(first),cell(second));
        here=second;time+=100;
        run.tick(this);
        assertFalse(run.circling());
        assertEquals(0,count(first));assertEquals(0,count(second));
        time+=2399;
        run.tick(this);
        assertEquals(1,lookups);
        here=run.target();time++;
        run.tick(this);
        assertEquals(2,lookups);
        run.release(this);
    }

    @Test void aMovingOrDepartingSwimmerEndsBothLegsImmediately() {
        for(boolean left:new boolean[]{false,true}) {
            here=origin;diver=origin.add(8,0,0);
            Run run=route();
            var first=run.tick(this).target();
            here=first;time++;
            var second=run.tick(this).target();
            assertTrue(run.circling());
            diver=left?null:diver.add(0,0,1.26);
            time++;
            assertNull(run.tick(this).target());
            assertFalse(run.circling());
            assertEquals(0,count(first));assertEquals(0,count(second));
            assertEquals(1,run.queries);
        }
    }

    @Test void aBoltReleasesBothClaimsAndBeatsThePose() {
        Run run=route();
        here=run.tick(this).target();time++;
        var second=run.tick(this).target();
        assertTrue(run.circling());
        hurt=++time;
        assertEquals(Phase.BOLT,run.tick(this).phase());
        assertFalse(run.circling());
        assertEquals(0,count(here));assertEquals(0,count(second));
    }

    @Test void noTurnThroughShallowsMissingWaterOrAStalledApproach() {
        for(int mode=0;mode<4;mode++) {
            shallow=mode==0;
            missing=mode==1?1:99;
            diver=origin.add(mode==2?3:8,0,0);
            Run run=route();
            var next=run.tick(this);
            if(mode==3) {
                assertNull(run.legCell());
                time+=p.legTicksMax()+SwimmerArc.APPROACH_ALLOWANCE;
                assertNull(run.tick(this).target());
                assertEquals(0,count(next.target()));
            } else assertTrue(next.target()==null||run.legCell()!=null);
            assertFalse(run.circling());
            run.release(this);
        }
    }

    @Test void evenWithoutABoltDestinationThePassEndsOnHurt() {
        Run run=route();
        here=run.tick(this).target();time++;
        var second=run.tick(this).target();
        assertTrue(run.circling());
        dry=true;
        hurt=++time;
        assertNull(run.tick(this).target());
        assertFalse(run.circling());
        assertEquals(0,count(here));assertEquals(0,count(second));
    }

    @Test void noBankOnAnOrdinaryLegAndNoFreshLookupBetweenDecisions() {
        diver=null;
        Run run=route();
        var step=run.tick(this);
        assertNotNull(run.legCell());
        diver=here.add(6,0,0);
        int sampled=reads;
        for(int i=1;i<=60;i++) {
            time++;
            assertEquals(step,run.tick(this));
            assertFalse(run.circling());
        }
        assertEquals(1,lookups);
        assertEquals(sampled,reads);
    }

    @Test void aFullSecondPointDoesNotReserveTheFirst() {
        Run run=route();
        Vec3 first=run.tick(this).target();
        here=first;time++;
        Vec3 second=run.tick(this).target();
        run.release(this);
        here=origin;
        for(int i=0;i<p.capacity();i++)
            assertTrue(claims.claim(cell(second),p.kind(),new UUID(22,i),p.capacity(),time));
        Run blocked=route();
        blocked.tick(this);
        assertEquals(0,count(first));
        assertEquals(p.capacity(),count(second));
        assertNotNull(blocked.legCell());
    }

    @Test void swimControlTurnsBothWaysWithoutCuttingAcrossTheDiver() {
        for(int side:new int[]{-1,1}) for(double d:new double[]{5,7,9.5,11.5,12})
                for(float initial:new float[]{-180,-90,0,90}) {
            turn=side;here=origin;diver=origin.add(d,0,0);
            var run=route();
            float yaw=initial;
            Vec3 velocity=Vec3.directionFromRotation(0,yaw).scale(MantaRay.SWIM_TOP);
            int bankTicks=0;
            for(int i=0;i<470;i++,time++) {
                var step=run.tick(this);
                if(run.circling()) bankTicks++;
                else if(bankTicks>0) break;
                assertNotNull(step.target(),"distance="+d+" side="+side+" initial="+initial+" tick="+i+" r="+here.distanceTo(diver));
                var line=step.target().subtract(here);
                float aim=(float)(Mth.atan2(line.z,line.x)*Mth.RAD_TO_DEG)-90;
                yaw=Mth.approachDegrees(yaw,aim,MantaRay.TURN_YAW);
                var push=Vec3.directionFromRotation(0,yaw).scale(SwimControl.factor(MantaRay.SWIM_TOP,1));
                velocity=velocity.add(push);
                here=here.add(velocity);
                velocity=velocity.scale(SwimControl.DRAG);
                assertTrue(here.distanceTo(diver)>p.never());
            }
            assertTrue(bankTicks>40&&bankTicks<p.legTicksMax(),"distance="+d+" yaw="+initial+" bank="+bankTicks);
            assertTrue((here.z-origin.z)*side<0);
            assertEquals(1,run.queries);
            run.release(this);
        }
    }
}
