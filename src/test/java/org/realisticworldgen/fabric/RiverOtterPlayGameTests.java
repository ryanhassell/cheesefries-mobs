package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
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
    /** Synchronous, including real water travel. Restore time before any other test can tick. */
    @GameTest public void riverOtterGlidesWithFlowUntilBreathOrFoodInterrupts(GameTestHelper helper) {
        var level=helper.getLevel();
        long time=level.getDefaultClockTime();
        var o=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        try {
            helper.setTime(12000);
            for(int x=0;x<8;x++) {
                helper.setBlock(x,1,3,Blocks.STONE);
                helper.setBlock(x,2,2,Blocks.STONE);
                helper.setBlock(x,2,4,Blocks.STONE);
                helper.setBlock(x,2,3,Blocks.WATER.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,x));
            }
            var start=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,3))).add(0,.45,0);
            o.setNoAi(true);
            o.snapTo(start);
            o.tick();
            o.setNoAi(false);
            o.setDeltaMovement(Vec3.ZERO);
            o.setAirSupply(o.getMaxAirSupply());
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            o.addAdditionalSaveData(out);
            var tag=out.buildResult();
            tag.putFloat("Fed",.92F);
            o.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            var ride=o.ride;
            helper.assertTrue(ride.canUse(),"calm adult finds surface stream beside stone bank");
            ride.start();
            for(int t=0;t<22;t++) {
                ride.tick();
                o.getMoveControl().tick();
                o.travelInWater(Vec3.ZERO,0,false,o.getY());
            }
            var delta=o.position().subtract(start);
            helper.assertTrue(ride.drifting()&&delta.x>1.0&&delta.x<1.4&&Math.abs(delta.z)<.05,
                    "moves with the water without swimming thrust");
            o.setItemSlot(EquipmentSlot.MAINHAND,Items.COD.getDefaultInstance());
            helper.assertFalse(ride.canContinueToUse(),"catch takes priority");
            o.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
            helper.assertTrue(ride.canContinueToUse(),"still safe before the breath");
            o.setAirSupply(RiverOtter.MAX_AIR/2);
            helper.assertFalse(ride.canContinueToUse(),"low air immediately releases play");
            ride.stop();
            o.setAirSupply(o.getMaxAirSupply());
            helper.assertFalse(ride.canUse()||ride.drifting(),"no immediate restart");
        } finally {
            o.discard();
            helper.setTime(time);
        }
        helper.succeed();
    }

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
        final boolean peers;
        Pool(GameTestHelper helper) {this(helper,false);}
        Pool(GameTestHelper helper,boolean peers) {
            this.helper=helper;
            this.peers=peers;
            int low=peers?0:1,high=peers?7:6;
            for(int x=low;x<=high;x++) for(int z=low;z<=high;z++) {
                helper.setBlock(x,1,z,Blocks.STONE);
                helper.setBlock(x,2,z,Blocks.WATER);
                helper.setBlock(x,3,z,Blocks.WATER);
            }
            origin=peers?Vec3.atLowerCornerOf(helper.absolutePos(new BlockPos(4,3,4))).add(1.25,0,0):
                    Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,3,2)));
            adult=add(peers,0,0);
            pup=add(true,peers?1.65:1.75,0);
        }
        RiverOtter add(boolean baby,double x,double z) {
            var level=helper.getLevel();
            var o=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
            o.setNoAi(true);
            o.setBaby(baby);
            o.setSilent(true);
            // Start peers at their still-water height. Spawning lower gives the first
            // pup an upward push that makes it ineligible during the second pup's scan.
            double height=peers?.83:(baby?.68:.54);
            o.snapTo(origin.add(x,height,z));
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

    @GameTest public void savedFenceLeadCancelsBothPupsBeforeTheirFirstStroke(GameTestHelper helper) {
        try(var pool=new Pool(helper,true)) {
            pool.join();
            var saved=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
            saved.store("leash",BlockPos.CODEC,pool.pup.blockPosition().above());
            pool.pup.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,helper.getLevel().registryAccess(),saved.buildResult()));
            var pending=pool.pup.getLeashData();
            helper.assertTrue(pending!=null&&!pool.pup.isLeashed(),"waiting for the saved fence knot");
            pool.adult.play.tick();
            helper.assertTrue(!pool.adult.play.canContinueToUse()&&!pool.pup.play.canContinueToUse()
                    &&pool.pup.getLeashData()==pending,"both pups stop and keep the lead intact");
        }
        helper.succeed();
    }

    @GameTest(maxTicks=300)
    public void twoPupsTradeTheLeadWithoutAHunt(GameTestHelper helper) {
        var pool=new Pool(helper,true);
        var inner=pool.adult;
        var outer=pool.pup;
        for(int leg=0;leg<4;leg++) {
            boolean first=(leg&1)==0;
            helper.runAfterDelay(43+leg*60,()->{
                helper.assertTrue(inner.doing()==(first?Doing.PLAY:Doing.CHASE)
                        &&outer.doing()==(first?Doing.CHASE:Doing.PLAY),"pups trade roles");
                helper.assertTrue(!outer.hunting()&&!inner.hunting()&&inner.getTarget()==null&&outer.getTarget()==null,
                        "no actual hunting");
                helper.assertTrue(inner.distanceTo(outer)>1.15&&inner.isInWater()&&outer.isInWater(),"separate water lanes");
                var center=pool.origin.add(-1.25,0,0);
                var a=inner.position().subtract(center);
                var b=outer.position().subtract(center);
                helper.assertTrue((a.z*b.x-a.x*b.z)*(first?1:-1)>.5,"runner physically leads");
            });
        }
        helper.runAfterDelay(278,()->{
            try(pool) {
                for(var o:new RiverOtter[]{inner,outer}) {
                    helper.assertTrue(o.doing()==Doing.IDLE&&!o.play.canUse()&&o.phase()==0,"released and resting");
                    helper.assertTrue(o.getHealth()==o.getMaxHealth()&&o.getMainHandItem().isEmpty(),"no bite or catch");
                }
            }
            helper.succeed();
        });
    }

    @GameTest(maxTicks=70)
    public void growthStopsBothPupsAndPreservesTheCatch(GameTestHelper helper) {
        var pool=new Pool(helper,true);
        helper.runAfterDelay(40,()->{
            try(pool) {
                helper.assertTrue(pool.pup.doing()==Doing.CHASE,"a pup is following");
                pool.adult.setAge(0);
                helper.assertFalse(pool.pup.play.canContinueToUse(),"one grew up");
                var catchItem=new ItemStack(Items.COD,2);
                pool.pup.setItemSlot(EquipmentSlot.MAINHAND,catchItem);
                pool.pup.play.tick();
                helper.assertTrue(pool.pup.doing()==Doing.IDLE&&pool.adult.doing()==Doing.IDLE,"joint release");
                helper.assertTrue(pool.pup.getMainHandItem()==catchItem&&catchItem.getCount()==2,"untouched catch");
            }
            helper.succeed();
        });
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
