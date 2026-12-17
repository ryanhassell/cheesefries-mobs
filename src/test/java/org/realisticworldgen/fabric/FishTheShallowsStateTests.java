package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.FishTheShallowsGoal;
import org.realisticworldgen.fabric.mob.FishTheShallowsGoal.Progress;
import org.realisticworldgen.fabric.mob.Meat;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** The fishing goal's state machine (chew, walk, patience) and the pieces of the station search that need no world. */
class FishTheShallowsStateTests {
    @BeforeAll static void bootstrap() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aChewOnTheStationRunsDownAndEnds() {
        var p=new Progress();
        p.startChew(Meat.EAT_TICKS);
        int ticks=0;Progress.Step last=null;
        while(p.chew>0&&ticks<1000) {last=p.step(true);ticks++;}
        assertEquals(Meat.EAT_TICKS,ticks);
        assertEquals(Progress.Step.CHEW_DONE,last);
        assertFalse(p.canContinue(true,false),"a full bear with nothing to chew still held the goal");
    }
    @Test void aBearPushedOffTheStationMidChewStillFinishesTheChew() {
        // The bug: off the station the tick took the walking branch, chew never fell, and canContinueToUse stayed true for ever.
        var p=new Progress();
        p.startChew(Meat.EAT_TICKS);
        int ticks=0;
        while(p.canContinue(true,false)&&ticks<10_000) {p.step(false);ticks++;}
        assertTrue(ticks<=Meat.EAT_TICKS,"the chew did not end while off the station: "+ticks+" ticks");
        assertEquals(0,p.chew);
    }
    @Test void aBearThatNeverReachesTheStationGivesItUpAtTheWalkLimit() {
        var p=new Progress();
        int ticks=0;
        while(p.canContinue(true,true)&&ticks<10_000) {p.step(false);ticks++;}
        assertEquals(FishTheShallowsGoal.WALK_LIMIT,ticks);
    }
    @Test void waitingAtTheStationEndsAtPatience() {
        var p=new Progress();
        int ticks=0;
        while(p.canContinue(true,true)&&ticks<10_000) {p.step(true);ticks++;}
        assertEquals(FishTheShallowsGoal.PATIENCE,ticks);
    }
    @Test void aHungerThatEndsStopsTheWaitButNotTheChew() {
        var p=new Progress();
        assertFalse(p.canContinue(true,false));
        p.startChew(5);
        assertTrue(p.canContinue(true,false),"a bear mid-chew was cut off by its belly filling");
    }
    @Test void stoppingWithNothingHeldNeverClearsTheHand() {
        // Only the empty-stack path is unit-tested: item components are not bound in a plain unit-test bootstrap, so the
        // clears-the-salmon path is covered by the client fixture (a salmon in the jaws, then an empty hand after the chew).
        assertFalse(FishTheShallowsGoal.holdsCatch(ItemStack.EMPTY,ItemStack.EMPTY));
    }
    @Test void candidatesBesideAFailedOneAreSkippedAndFarOnesAreNot() {
        var failed=List.of(new BlockPos(10,60,10));
        assertTrue(FishTheShallowsGoal.nearAny(failed,new BlockPos(11,60,12),FishTheShallowsGoal.CLUSTER));
        assertTrue(FishTheShallowsGoal.nearAny(failed,new BlockPos(9,58,8),FishTheShallowsGoal.CLUSTER));
        assertFalse(FishTheShallowsGoal.nearAny(failed,new BlockPos(13,60,10),FishTheShallowsGoal.CLUSTER));
        assertFalse(FishTheShallowsGoal.nearAny(List.of(),new BlockPos(0,0,0),FishTheShallowsGoal.CLUSTER));
    }
    @Test void aWholeUnreachableLipCostsAFewClustersNotTwentyFiveBlocks() {
        // 5x5 block lip: counted per block it would burn the 10-candidate budget more than twice over; per cluster it is four.
        var failed=new java.util.ArrayList<BlockPos>();
        int clusters=0;
        for(int x=0;x<5;x++) for(int z=0;z<5;z++) {
            var at=new BlockPos(x,60,z);
            if(FishTheShallowsGoal.nearAny(failed,at,FishTheShallowsGoal.CLUSTER)) continue;
            failed.add(at);clusters++;
        }
        assertEquals(4,clusters);
        assertTrue(clusters<FishTheShallowsGoal.MAX_TRIED);
    }
    @Test void aStationMustBeWithinASwipeOfTheSchool() {
        var school=List.of(new net.minecraft.world.phys.Vec3(10.5,60.5,10.5),new net.minecraft.world.phys.Vec3(30.5,60.5,10.5));
        double r=FishTheShallowsGoal.REACH+1.0;
        assertTrue(FishTheShallowsGoal.anyWithin(school,new BlockPos(12,60,10),r));
        assertFalse(FishTheShallowsGoal.anyWithin(school,new BlockPos(10,60,22),r),"a bank 12 blocks from the fish counted as a station");
        assertFalse(FishTheShallowsGoal.anyWithin(school,new BlockPos(12,66,10),r),"a ledge 6 blocks above the fish counted");
        assertFalse(FishTheShallowsGoal.anyWithin(List.of(),new BlockPos(0,0,0),r));
    }
    @Test void aLipOfADeepPlungePoolReachesFurtherThanAWader() {
        // The fish stack 4.4 blocks from the lip of a pool too deep to wade: out of a wader's reach, within a leaning bear's.
        var school=List.of(new net.minecraft.world.phys.Vec3(10.5,60.5,10.5));
        var lip=new BlockPos(14,60,10);
        assertFalse(FishTheShallowsGoal.anyWithin(school,lip,FishTheShallowsGoal.reach(true)+1.0));
        assertTrue(FishTheShallowsGoal.anyWithin(school,lip,FishTheShallowsGoal.reach(false)+1.0),"the lip of a deep plunge pool was not a station");
        assertTrue(FishTheShallowsGoal.reach(false)>FishTheShallowsGoal.reach(true));
        assertFalse(FishTheShallowsGoal.anyWithin(school,new BlockPos(18,60,10),FishTheShallowsGoal.reach(false)+1.0),"a bank 8 blocks off counted");
    }
    @Test void densestCountSizesTheSchool() {
        var v=net.minecraft.world.phys.Vec3.ZERO;
        var points=List.of(v,new net.minecraft.world.phys.Vec3(30,0,0),new net.minecraft.world.phys.Vec3(31,0,1),new net.minecraft.world.phys.Vec3(32,0,0));
        assertEquals(3,FishTheShallowsGoal.densestCount(points,FishTheShallowsGoal.SCHOOL));
        assertEquals(0,FishTheShallowsGoal.densestCount(List.of(),FishTheShallowsGoal.SCHOOL));
    }
    @Test void anEmptyStationIsRememberedAndAFedOneIsNot() {
        int p=FishTheShallowsGoal.PATIENCE;
        assertTrue(FishTheShallowsGoal.shouldRemember(0,p,false),"waited the whole patience with nothing and chose the same station again");
        assertFalse(FishTheShallowsGoal.shouldRemember(0,p,true));
        assertFalse(FishTheShallowsGoal.shouldRemember(10,p-1,false),"stopped early (full belly) counted as an empty station");
        assertTrue(FishTheShallowsGoal.shouldRemember(FishTheShallowsGoal.WALK_LIMIT,0,true));
    }
    @Test void aRememberedStationBlocksItsClusterUntilForgiven() {
        var m=new FishTheShallowsGoal.Memory();
        m.remember(new BlockPos(10,60,10),1000);
        assertTrue(m.blocks(new BlockPos(11,60,11),500));
        assertFalse(m.blocks(new BlockPos(20,60,10),500));
        assertFalse(m.blocks(new BlockPos(10,60,10),1000),"never forgiven");
        for(int i=0;i<FishTheShallowsGoal.Memory.SLOTS;i++) m.remember(new BlockPos(100+i*10,60,0),1000);
        assertFalse(m.blocks(new BlockPos(10,60,10),500),"the oldest slot was not recycled");
        assertTrue(m.blocks(new BlockPos(100,60,0),500));
    }
    @Test void aBearOnTheBankStillNoticesTheRunAndTheLookIsThrottled() {
        var w=new org.realisticworldgen.fabric.mob.RunWatch();
        int[] asked={0};
        assertTrue(w.noticed(0,false,()->{asked[0]++;return true;}),"a run in sight was not noticed from the bank");
        assertTrue(w.noticed(10,false,()->{asked[0]++;return false;}),"the wider look ran again inside its interval");
        assertEquals(1,asked[0]);
        assertFalse(w.noticed(org.realisticworldgen.fabric.mob.RunWatch.EVERY,false,()->{asked[0]++;return false;}));
        assertEquals(2,asked[0]);
        assertTrue(w.noticed(org.realisticworldgen.fabric.mob.RunWatch.EVERY+1,true,()->{throw new AssertionError("free test must not pay for the look");}));
    }
    @Test void aBearAskingEveryTickPaysForTheBoxQueryOncePerInterval() {
        // BrownBear.running() is asked every tick by a bear that is not hungry; the entity box query behind it must not be.
        var w=new org.realisticworldgen.fabric.mob.RunWatch();
        int[] asked={0};
        int every=org.realisticworldgen.fabric.mob.RunWatch.EVERY;
        for(long now=0;now<every*5L;now++) w.noticed(now,false,()->{asked[0]++;return false;});
        assertEquals(5,asked[0],"the box query ran more than once per interval");
    }
    @Test void aClockThatRunsBackwardAsksAgain() {
        var w=new org.realisticworldgen.fabric.mob.RunWatch();
        int[] asked={0};
        w.noticed(1000,false,()->{asked[0]++;return true;});
        assertTrue(w.noticed(5,false,()->{asked[0]++;return true;}));
        assertEquals(2,asked[0],"a world reload left a stale answer");
    }
    @Test void theRememberedStationListIsCapped() {
        var m=new FishTheShallowsGoal.Memory();
        for(int i=0;i<FishTheShallowsGoal.Memory.SLOTS*3;i++) m.remember(new BlockPos(i*10,60,0),1000);
        int blocked=0;
        for(int i=0;i<FishTheShallowsGoal.Memory.SLOTS*3;i++) if(m.blocks(new BlockPos(i*10,60,0),500)) blocked++;
        assertEquals(FishTheShallowsGoal.Memory.SLOTS,blocked,"the list grew past its cap or lost a live entry");
        assertEquals(16,FishTheShallowsGoal.Memory.SLOTS);
    }
}
