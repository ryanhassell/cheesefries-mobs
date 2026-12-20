package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.HerdRingGoal;
import org.realisticworldgen.fabric.mob.NeedGoals;
import org.realisticworldgen.fabric.mob.WaryGoal;

public class ElephantSprayGameTests {
    private static final class Bank implements AutoCloseable {
        final GameTestHelper helper;
        final Elephant cow,calf;
        final BlockPos source;
        final NeedGoals.Drink drink;
        Bank(GameTestHelper helper) {
            this.helper=helper;
            for(int x=0;x<=6;x++) for(int z=0;z<=6;z++) {
                helper.setBlock(x,0,z,Blocks.STONE);
                helper.setBlock(x,1,z,Blocks.DIRT);
            }
            helper.setBlock(1,1,2,Blocks.WATER);
            source=helper.absolutePos(new BlockPos(1,1,2));
            cow=add(1,false);
            calf=add(5,true);
            var goals=cow.getGoalSelector().getAvailableGoals();
            drink=(NeedGoals.Drink)goals.stream().map(w->w.getGoal()).filter(NeedGoals.Drink.class::isInstance)
                    .findFirst().orElseThrow();
            int rank=goals.stream().filter(w->w.getGoal()==cow.spray).findFirst().orElseThrow().getPriority();
            for(var type:new Class<?>[]{WaryGoal.class,ElephantChargeGoal.class,HerdRingGoal.class,NeedGoals.Drink.class})
                helper.assertTrue(goals.stream().anyMatch(w->type.isInstance(w.getGoal())&&w.getPriority()<rank),
                        type.getSimpleName()+" has priority");
            // Drive the actual drink to a precise interruption point, then let the two
            // selectors run the demonstration without wandering to another waterhole.
            for(var animal:new Elephant[]{cow,calf}) animal.getGoalSelector().removeAllGoals(g->g!=animal.spray);
        }

        Elephant add(int x,boolean young) {
            var level=helper.getLevel();
            var e=ElephantContent.ELEPHANT.create(level,EntitySpawnReason.COMMAND);
            e.setBaby(young);
            e.setSilent(true);
            e.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x,2,1))));
            // A completed drink normally follows many grounded ticks. Settle on
            // the bank using collision physics before starting the timed drink.
            e.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,-.08,0));
            e.setDeltaMovement(0,-.08,0);
            helper.assertTrue(e.onGround(),"elephant settled on the bank");
            e.setYRot(0);
            helper.assertTrue(level.addFreshEntity(e),"elephant placed on bank");
            var mind=new CompoundTag();
            mind.putFloat("Thirst",young?0:1);
            mind.putFloat("Hunger",0);
            mind.putFloat("Fatigue",0);
            mind.putLong("Water",source.asLong());
            var saved=new CompoundTag();
            saved.put("Mind",mind);
            e.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved));
            e.mind().tick(e);
            return e;
        }

        void sip(int ticks) {
            helper.assertFalse(cow.spray.canUse(),"remembered water alone is insufficient");
            // The first random column in the three-block memory area is the known source.
            cow.getRandom().setSeed(38);
            helper.assertTrue(drink.canUse(),"thirst starts a drink");
            drink.start();
            for(int i=0;i<ticks;i++) drink.tick();
            drink.stop();
            cow.mind().tick(cow);
            helper.assertTrue((cow.mind().drankAt()>=0)==(ticks==60),"only completed drink is recorded");
        }

        @Override public void close() {cow.discard();calf.discard();}
    }

    private static void copy(GameTestHelper helper,boolean wet) {
        var b=new Bank(helper);
        b.sip(60);
        if(wet) helper.setBlock(5,1,2,Blocks.WATER);
        helper.runAfterDelay(38,()->{
            helper.assertTrue(b.cow.work()==Elephant.Work.SPRAY&&b.cow.sprayTick()>=ElephantSprayGoal.JET,"adult first");
            helper.assertTrue(b.calf.sprayTick()<0,"calf waits to copy");
        });
        helper.runAfterDelay(67,()->{
            helper.assertTrue(b.calf.work()==Elephant.Work.SPRAY,"calf copies the lift");
            helper.assertTrue(b.calf.scooping()==wet,"only a wet calf scoops");
        });
        helper.runAfterDelay(126,()->{
            try(b) {
                helper.assertTrue(b.cow.sprayTick()<0&&b.calf.sprayTick()<0,"both finished");
                helper.assertTrue(!b.cow.spray.canUse()&&!b.calf.spray.canUse(),"no repeat");
                helper.assertTrue(helper.getLevel().getBlockState(b.source).is(Blocks.WATER),"source untouched");
                helper.assertTrue(b.calf.mind().drankAt()<0,"imitation is not a free drink");
            }
            helper.succeed();
        });
    }

    @GameTest(maxTicks=140) public void calfDipsItsOwnTrunkAndCopies(GameTestHelper helper) {copy(helper,true);}
    @GameTest(maxTicks=140) public void calfOnDryLandOnlyCopiesTheLift(GameTestHelper helper) {copy(helper,false);}

    @GameTest public void unfinishedDrinkOrCoveredWaterGivesNoSpray(GameTestHelper helper) {
        try(var b=new Bank(helper)) {
            b.sip(59);
            helper.assertFalse(b.cow.spray.canUse(),"no spray from an interrupted drink");
        }
        try(var b=new Bank(helper)) {
            b.sip(60);
            helper.setBlock(1,2,2,Blocks.ICE);
            helper.assertFalse(b.cow.spray.canUse(),"no spray through ice");
        }
        helper.succeed();
    }

    @GameTest public void alarmCourtshipOrHeldFoodInterruptsBeforeTheLesson(GameTestHelper helper) {
        for(int test=0;test<3;test++) try(var b=new Bank(helper)) {
            b.sip(60);
            helper.assertTrue(b.cow.spray.canUse(),"adult ready");
            b.cow.spray.start();
            b.cow.spray.tick();
            helper.assertTrue(b.cow.sprayTick()>=0,"began lift");
            var cane=new ItemStack(Items.SUGAR_CANE,2);
            if(test==0) b.cow.setAlarm(true);
            if(test==1) b.cow.setInLoveTime(200);
            if(test==2) b.cow.setItemSlot(EquipmentSlot.MAINHAND,cane);
            b.cow.spray.tick();
            helper.assertTrue(b.cow.sprayTick()<0&&!b.calf.spray.canUse(),"cancelled before demonstration");
            if(test==2) helper.assertTrue(b.cow.getMainHandItem()==cane&&cane.getCount()==2,"food untouched");
        }
        helper.succeed();
    }

    @GameTest(maxTicks=95) public void calfBreaksOffWhenItsAdultIsAlarmed(GameTestHelper helper) {
        var b=new Bank(helper);
        b.sip(60);
        helper.runAfterDelay(68,()->{
            try(b) {
                helper.assertTrue(b.calf.sprayTick()>=0,"imitating");
                b.cow.setAlarm(true);
                b.calf.spray.tick();
                helper.assertTrue(b.calf.sprayTick()<0,"released on alarm");
            }
            helper.succeed();
        });
    }
}
