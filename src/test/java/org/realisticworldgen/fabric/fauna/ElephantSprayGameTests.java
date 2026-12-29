package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.DigSeepGoal;
import org.realisticworldgen.fabric.mob.HerdRingGoal;
import org.realisticworldgen.fabric.mob.NeedGoals;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.PushTreeGoal;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.TreePushes;
import org.realisticworldgen.fabric.mob.WaryGoal;

public class ElephantSprayGameTests {
    @GameTest public void savannaBullsNeedRoomBelowBranches(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(2,100,2));
        var branch=at.offset(1,3,1);
        var floor=level.getBlockState(at.below());
        var old=level.getBlockState(branch);
        h.assertTrue(floor.isAir()&&old.isAir(),"clear acacia fixture");
        try {
            level.setBlock(at.below(),Blocks.GRASS_BLOCK.defaultBlockState(),18);
            for(var reason:java.util.List.of(EntitySpawnReason.NATURAL,EntitySpawnReason.CHUNK_GENERATION)) {
                for(var type:java.util.List.of(ElephantContent.ELEPHANT,GiraffeContent.GIRAFFE)) {
                    var mob=type.create(level,reason);
                    mob.snapTo(Vec3.atBottomCenterOf(at));
                    boolean elephant=mob instanceof Elephant;
                    mob.getRandom().setSeed(elephant?2L:0L);
                    level.setBlock(branch,Blocks.ACACIA_LOG.defaultBlockState(),18);
                    h.assertTrue(level.noBlockCollision(mob,mob.getBoundingBox()),"registered body fits "+type);
                    h.assertFalse(mob.checkSpawnRules(level,reason),"bull clips acacia "+type+" "+reason);
                    h.assertTrue(mob.checkSpawnRules(level,EntitySpawnReason.SPAWN_ITEM_USE),"egg unchanged");
                    level.setBlock(branch,old,18);
                    h.assertTrue(mob.checkSpawnRules(level,reason),"clear site "+type);
                    mob.finalizeSpawn(level,level.getCurrentDifficultyAt(at),reason,null);
                    mob.refreshDimensions();
                    h.assertTrue(mob.getScale()==(float)(elephant?Elephant.BULL_SCALE:Giraffe.BULL_SCALE)
                            &&level.noBlockCollision(mob,mob.getBoundingBox()),"open bull "+type);
                    level.setBlock(branch,Blocks.ACACIA_LOG.defaultBlockState(),18);
                    h.assertFalse(level.noBlockCollision(mob,mob.getBoundingBox()),"branch reaches bull "+type);
                }
            }
        } finally {
            level.setBlock(branch,old,18);
            level.setBlock(at.below(),floor,18);
        }
        h.succeed();
    }

    /** BF-B6. Exercise the installed push, its actual claims and the herd notification in one server turn. */
    @GameTest public void fallenAcaciaFeedsOnlyNearbyCalmAdults(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,96,3));
        var base=new BlockPos((at.getX()&~15)+8,at.getY(),(at.getZ()&~15)+8);
        var stand=base.west();
        var oldLog=base.offset(1,0,-5);
        var horizontal=Blocks.ACACIA_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        var now=level.getGameTime();
        var claims=Spots.Claims.of(level);
        var chunk=NaturalSite.chunk(base);
        var priorSites=SiteLedger.of(level);
        var priorPushes=TreePushes.of(level);
        var rules=level.getGameRules();
        var griefing=rules.get(GameRules.MOB_GRIEFING);
        var cow=ElephantContent.ELEPHANT.create(level,EntitySpawnReason.COMMAND);
        var near=ElephantContent.ELEPHANT.create(level,EntitySpawnReason.COMMAND);
        var far=ElephantContent.ELEPHANT.create(level,EntitySpawnReason.COMMAND);
        var push=cow.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(PushTreeGoal.class::isInstance).map(PushTreeGoal.class::cast).findFirst().orElseThrow();
        var herd=java.util.List.of(cow,near,far);
        var reserved=java.util.List.of(base.north(),base.south(),base.east());
        var floor=base.offset(-3,-1,-6);
        var top=base.offset(4,3,4);
        h.assertTrue(level.hasChunksAt(base.offset(-17,-3,-17),base.offset(17,5,17)),"loaded push search");
        h.assertTrue(level.getEntitiesOfClass(Elephant.class,new net.minecraft.world.phys.AABB(base)
                .inflate(PushTreeGoal.HERD+4)).isEmpty(),"isolated herd cooldown");
        for(var p:BlockPos.betweenClosed(floor,top)) h.assertTrue(level.getBlockState(p).isAir(),"empty test volume");
        try {
            // No world tick can observe the temporary quota counters. Re-running the test cannot spend the day cap.
            level.getDataStorage().set(SiteLedger.TYPE,new SiteLedger());
            level.getDataStorage().set(TreePushes.TYPE,new TreePushes());
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            for(var p:BlockPos.betweenClosed(floor,base.offset(4,-1,4))) level.setBlock(p,Blocks.DIRT.defaultBlockState(),18);
            for(var p:java.util.List.of(base,base.above())) level.setBlock(p,Blocks.ACACIA_LOG.defaultBlockState(),18);
            var centre=Vec3.atBottomCenterOf(base);
            cow.snapTo(centre.add(-1.5,0,0));
            near.snapTo(centre.add(2,0,2.5));
            far.snapTo(centre.add(-1.5,0,-5));
            for(var e:herd) {
                e.setSilent(true);
                e.getGoalSelector().removeAllGoals(g->true);
                e.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,-.08,0));
                e.setDeltaMovement(0,-.08,0);
                h.assertTrue(e.onGround()&&level.addFreshEntity(e)&&level.getEntity(e.getUUID())==e,"tracked adult");
            }
            // Only the western stand remains available. Seed 1 passes the first one-in-four roll.
            for(var p:reserved) h.assertTrue(claims.claim(p,PushTreeGoal.CLAIM,far.getUUID(),1,now),"reserved side");
            cow.getRandom().setSeed(1);
            boolean found=false;
            for(int i=0;i<PushTreeGoal.LOOK_EVERY&&!found;i++) found=push.canUse();
            h.assertTrue(found&&claims.holders(stand,PushTreeGoal.CLAIM,null,now)==1
                    &&!claims.free(stand,PushTreeGoal.CLAIM,near.getUUID(),1,now),"exclusive west stand");
            // Same species and axis, within reach of the third adult but never part of the falling tree.
            level.setBlock(oldLog,horizontal,18);
            push.start();
            for(int i=0;i<PushTreeGoal.FALL_AT;i++) push.tick();
            h.assertTrue(level.getBlockState(base).is(Blocks.ACACIA_LOG)&&TreePushes.of(level).pushed(chunk)==0,
                    "no premature push");
            push.tick();
            h.assertTrue(level.getBlockState(base).isAir()&&level.getBlockState(base.above()).isAir()
                    &&level.getBlockState(base.east())==horizontal&&level.getBlockState(base.east(2))==horizontal,
                    "two standing logs laid east");
            h.assertTrue(TreePushes.of(level).pushed(chunk)==1
                    &&NaturalSite.check(level,base,PushTreeGoal.QUOTA)==NaturalSite.Verdict.CHUNK_CAP,
                    "one successful push, both quotas charged");
            for(var e:herd) {
                h.assertTrue(e.nextPush()>=now+PushTreeGoal.DAY_TICKS,"daily limit reaches this adult");
                e.tick();
            }
            h.assertTrue(cow.work()==Elephant.Work.PUSH&&near.work()==Elephant.Work.BROWSE
                    &&far.work()==Elephant.Work.IDLE,"neighbour browses, pusher still leaning, old log ignored");
            var hunger=near.mind().hunger();
            near.setAlarm(true);
            near.tick();
            h.assertTrue(near.work()==Elephant.Work.IDLE&&near.mind().hunger()==hunger,"next tick cancels before eating");
            for(int i=PushTreeGoal.FALL_AT+1;i<PushTreeGoal.PUSH_TICKS;i++) push.tick();
            h.assertFalse(push.canContinueToUse(),"lean completed");
            push.stop();
            h.assertTrue(claims.free(stand,PushTreeGoal.CLAIM,near.getUUID(),1,now),"stand released");
            cow.tick();
            h.assertTrue(cow.work()==Elephant.Work.BROWSE,"pusher browses after the lean");
            for(int i=0;i<42;i++) near.tick();
            far.tick();
            h.assertTrue(near.calm()&&near.work()==Elephant.Work.IDLE&&near.mind().hunger()==hunger,
                    "clearing the alarm does not resume the cancelled bite");
            h.assertTrue(far.work()==Elephant.Work.IDLE&&TreePushes.of(level).pushed(chunk)==1,"one push only");
            for(var p:BlockPos.betweenClosed(floor,top)) {
                boolean trunk=p.equals(base.east())||p.equals(base.east(2))||p.equals(oldLog);
                var expected=p.getY()==floor.getY()?Blocks.DIRT.defaultBlockState():trunk?horizontal:Blocks.AIR.defaultBlockState();
                h.assertTrue(level.getBlockState(p)==expected,"no block lost or added by browsing at "+p);
            }
        } finally {
            push.stop();
            for(var p:reserved) claims.release(p,PushTreeGoal.CLAIM,far.getUUID());
            for(var e:herd) e.discard();
            for(var p:BlockPos.betweenClosed(floor,top)) if(!level.getBlockState(p).isAir()) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
            rules.set(GameRules.MOB_GRIEFING,griefing,level.getServer());
            level.getDataStorage().set(TreePushes.TYPE,priorPushes);
            level.getDataStorage().set(SiteLedger.TYPE,priorSites);
        }
        h.succeed();
    }

    private static final class Bank implements AutoCloseable {
        final GameTestHelper helper;
        final Elephant cow,calf;
        final BlockPos source;
        final NeedGoals.Drink drink;
        final DigSeepGoal seep;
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
            seep=(DigSeepGoal)goals.stream().map(w->w.getGoal()).filter(DigSeepGoal.class::isInstance)
                    .findFirst().orElseThrow();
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

    @GameTest public void freshSeepDrawIsOnceOnlyAndDoesNotAdvanceTheDrink(GameTestHelper h) {
        for(boolean block:new boolean[]{true,false})try(var b=new Bank(h)) {
            var cow=b.cow;
            cow.snapTo(Vec3.atBottomCenterOf(b.source.above().south(3)));
            cow.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,-.08,0));
            cow.setYBodyRot(180);
            b.seep.offer(b.source);
            h.assertTrue(b.seep.canUse(),"herd member accepts the fresh hole");
            b.seep.start();
            try {
                for(int sip=1;sip<=60;sip++) {
                    if(block&&sip==23)h.getLevel().setBlockAndUpdate(b.source.above(2).south(),Blocks.STONE.defaultBlockState());
                    if(block&&sip==24)h.getLevel().setBlockAndUpdate(b.source.above(2).south(),Blocks.AIR.defaultBlockState());
                    h.assertTrue(b.seep.canContinueToUse(),"source stays open");
                    b.seep.tick();
                    boolean active=sip>=6&&sip<=41&&(!block||sip<23);
                    // We step the goal within one server turn. The client clock must not advance per callback.
                    h.assertTrue(cow.drawTick()==(active?1:0),"one draw, no restart at "+sip);
                    h.assertTrue(cow.seepWater().isPresent()==active,"only sync the active opening");
                    h.assertTrue((cow.mind().drankAt()>=0)==(sip==60),"unchanged drink credit");
                }
            } finally {b.seep.stop();}
        }
        h.succeed();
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
