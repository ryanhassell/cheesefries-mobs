package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;
import org.realisticworldgen.fabric.mob.BreathGoal;
import org.realisticworldgen.fabric.mob.ChaseFishGoal;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.HoltGoal;
import org.realisticworldgen.fabric.mob.SlideGoal;
import org.realisticworldgen.fabric.mob.WaryGoal;

/** Real swim controls and goal selectors in a small, still pool. */
public class RiverOtterPlayGameTests {
    @GameTest
    public void riverOtterLeavesReleasedAndNewlyProtectedCrayfishAlone(GameTestHelper helper) {
        var level=helper.getLevel();
        var otter=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var original=CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.COMMAND);
        original.setVariant(CrayfishVariant.GHOST);
        var bucket=original.getBucketItemStack();
        original.saveToBucketTag(bucket);
        var pet=CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.BUCKET);
        pet.loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
        pet.setFromBucket(true);
        var wild=CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.COMMAND);
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,96,2)));
        otter.snapTo(at);
        pet.snapTo(at.add(.4,0,0));
        wild.snapTo(at.add(.8,0,0));
        try {
            helper.assertTrue(level.addFreshEntity(pet)&&pet.variant()==CrayfishVariant.GHOST,"released ghost crayfish");
            var scan=new ChaseFishGoal(otter,otter,otter,1,()->true,(meal,worth)->{});
            helper.assertFalse(scan.canUse(),"a released crayfish is not quarry");
            helper.assertTrue(level.addFreshEntity(wild),"wild crayfish present");
            var chase=new ChaseFishGoal(otter,otter,otter,1,()->true,(meal,worth)->{});
            helper.assertTrue(chase.canUse(),"wild crayfish remains eligible");
            chase.start();
            helper.assertTrue(chase.canContinueToUse(),"chasing the wild crayfish");
            wild.setPersistenceRequired();
            helper.assertFalse(chase.canContinueToUse(),"protection interrupts the chase");
            chase.tick();
            helper.assertTrue(!chase.hunting()&&pet.isAlive()&&wild.isAlive()&&otter.getMainHandItem().isEmpty(),
                    "no catch on a skipped continuation check");
        } finally {
            wild.discard();
            pet.discard();
        }
        helper.succeed();
    }

    private static final class Pool implements AutoCloseable {
        final GameTestHelper helper;
        final RiverOtter adult,pup;
        final Vec3 origin;
        Pool(GameTestHelper helper) {
            this.helper=helper;
            for(int x=1;x<=6;x++) for(int z=1;z<=6;z++) {
                helper.setBlock(x,1,z,Blocks.STONE);
                helper.setBlock(x,2,z,Blocks.WATER);
                helper.setBlock(x,3,z,Blocks.WATER);
            }
            origin=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,3,2)));
            adult=add(false,0,0);
            pup=add(true,1.75,0);
        }
        RiverOtter add(boolean baby,double x,double z) {
            var level=helper.getLevel();
            var o=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
            o.setNoAi(true);
            o.setBaby(baby);
            o.setSilent(true);
            o.snapTo(origin.add(x,baby?.68:.54,z));
            o.tick();
            o.setNoAi(false);
            o.setAirSupply(o.getMaxAirSupply());
            o.setDeltaMovement(Vec3.ZERO);
            // Check the real selector before isolating pair motion from the other routines.
            var goals=o.getGoalSelector().getAvailableGoals();
            int rank=goals.stream().filter(w->w.getGoal()==o.play).findFirst().orElseThrow().getPriority();
            for(var type:new Class<?>[]{BreathGoal.class,WaryGoal.class,BreedGoal.class,FollowParentGoal.class,
                    SlideGoal.class,ChaseFishGoal.class,HoltGoal.class,FollowLeaderGoal.class}) {
                helper.assertTrue(goals.stream().anyMatch(w->type.isInstance(w.getGoal())&&w.getPriority()<rank),
                        type.getSimpleName()+" takes priority over play");
            }
            o.getGoalSelector().removeAllGoals(g->g!=o.play);
            helper.assertTrue(o.isInWater()&&level.addFreshEntity(o),"test otter in water");
            return o;
        }
        void join() {
            helper.assertTrue(pup.play.canUse(),"pup invites nearby adult");
            pup.play.start();
            pup.play.tick();
            helper.assertTrue(adult.doing()==Doing.IDLE&&pup.doing()==Doing.IDLE,"no unaccepted play");
            helper.assertTrue(adult.play.canUse(),"adult free to join");
            adult.play.start();
            helper.assertTrue(adult.play.canContinueToUse()&&pup.play.canContinueToUse(),"both accepted");
        }
        void playing() {
            helper.assertTrue(adult.doing()==Doing.PLAY&&pup.doing()==Doing.PLAY,"both swimming");
            helper.assertTrue(adult.phase()>0&&Math.abs(adult.phase()-pup.phase())<.04,"shared phase");
        }
        @Override public void close() {pup.discard();adult.discard();}
    }

    @GameTest(maxTicks=96)
    public void pairSwimsAndCoastsInsideThePool(GameTestHelper helper) {
        var pool=new Pool(helper);
        helper.runAfterDelay(28,pool::playing);
        helper.runAfterDelay(75,()->{
            try(pool) {
                var a=pool.adult;
                var p=pool.pup;
                helper.assertTrue(a.doing()==Doing.IDLE&&p.doing()==Doing.IDLE,"both finished");
                for(var o:new RiverOtter[]{a,p}) {
                    double distance=o.getZ()-pool.origin.z;
                    helper.assertTrue(distance>1.7&&distance<RiverOtterPlayGoal.RUN,"local forward travel "+distance);
                    helper.assertTrue(o.isInWater()&&o.getDeltaMovement().horizontalDistance()<.015,"coasted in water");
                    helper.assertTrue(o.phase()==0&&!o.play.canUse(),"cooldown and phase reset");
                }
                helper.assertTrue(p.getX()-a.getX()>1.15,"separate lanes");
            }
            helper.succeed();
        });
    }

    @GameTest(maxTicks=60)
    public void aCatchEndsBothTurnsWithoutConsumingOrClearingTheItem(GameTestHelper helper) {
        var pool=new Pool(helper);
        helper.runAfterDelay(28,()->{
            try(pool) {
                pool.playing();
                var meal=new ItemStack(Items.SALMON,2);
                pool.adult.setItemSlot(EquipmentSlot.MAINHAND,meal);
                pool.pup.play.tick();
                helper.assertTrue(pool.adult.doing()==Doing.IDLE&&pool.pup.doing()==Doing.IDLE,"both stop for catch");
                helper.assertTrue(pool.adult.getMainHandItem()==meal&&meal.getCount()==2,"intact held catch");
            }
            helper.succeed();
        });
    }

    @GameTest public void airCourtshipGrowthAndSeparationCancelBothGoals(GameTestHelper helper) {
        for(int i=0;i<6;i++) try(var pool=new Pool(helper)) {
            pool.join();
            var a=pool.adult;
            var p=pool.pup;
            switch(i) {
                case 0 -> p.setAirSupply(RiverOtter.MAX_AIR/2);
                case 1 -> a.setInLoveTime(80);
                case 2 -> p.setAge(0);
                case 3 -> a.snapTo(a.position().add(0,0,2));
                case 4 -> p.hurtTime=8;
                case 5 -> a.setDoing(Doing.CHASE);
            }
            helper.assertFalse(a.play.canContinueToUse()||p.play.canContinueToUse(),"both cancel "+i);
            a.play.stop();
            p.play.stop();
            if(i==5) helper.assertTrue(a.doing()==Doing.CHASE,"new action preserved");
        }
        helper.succeed();
    }

    @GameTest public void noPlayThroughIceOrAnotherOtter(GameTestHelper helper) {
        try(var pool=new Pool(helper)) {
            helper.setBlock(4,4,5,Blocks.ICE);
            helper.assertFalse(pool.pup.play.canUse(),"ice blocks access to air");
            helper.setBlock(4,4,5,Blocks.AIR);
        }
        try(var pool=new Pool(helper)) {
            var third=pool.add(false,1.75,3);
            try {helper.assertFalse(pool.pup.play.canUse(),"occupied route");}
            finally {third.discard();}
        }
        helper.succeed();
    }
}
