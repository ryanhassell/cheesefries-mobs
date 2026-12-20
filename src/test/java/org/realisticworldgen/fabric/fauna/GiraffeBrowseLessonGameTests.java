package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BrowseHighGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.NeedGoals;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.WaryGoal;

public class GiraffeBrowseLessonGameTests {
    private static final class Tree implements AutoCloseable {
        final GameTestHelper helper;
        final Giraffe cow,calf;
        final BlockPos overhead,tip;
        final Spots.Claims claims;

        Tree(GameTestHelper helper,boolean automatic) {
            this.helper=helper;
            for(int x=0;x<7;x++) for(int z=0;z<6;z++) helper.setBlock(x,1,z,Blocks.DIRT);
            var leaves=Blocks.ACACIA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
            for(int z=1;z<=3;z++) helper.setBlock(2,6,z,leaves);
            overhead=helper.absolutePos(new BlockPos(2,6,1));
            tip=helper.absolutePos(new BlockPos(2,6,3));
            claims=Spots.Claims.of(helper.getLevel());
            cow=add(2,1,false);
            calf=add(4,2,true);
            var goals=calf.getGoalSelector().getAvailableGoals();
            int rank=goals.stream().filter(w->w.getGoal()==calf.lesson).findFirst().orElseThrow().getPriority();
            for(var type:new Class<?>[]{WaryGoal.class,GiraffeKickGoal.class,NeedGoals.Drink.class,
                    BrowseHighGoal.class,FollowMotherGoal.class,NeedGoals.Rest.class})
                helper.assertTrue(goals.stream().anyMatch(w->type.isInstance(w.getGoal())&&w.getPriority()<rank),
                        type.getSimpleName()+" has priority");
            // Reproduce BrowseHighGoal's arrival, without racing another test's
            // herd watcher for the shared 48-block heightmap search.
            cow.getGoalSelector().removeAllGoals(g->true);
            calf.getGoalSelector().removeAllGoals(g->!automatic||g!=calf.lesson);
            helper.assertTrue(claims.claim(overhead,BrowseHighGoal.LEAF,cow.getUUID(),1,helper.getLevel().getGameTime()),
                    "adult's leaf reserved");
            cow.setBrowsing(true);
        }

        Giraffe add(int x,int z,boolean baby) {
            var level=helper.getLevel();
            var g=GiraffeContent.GIRAFFE.create(level,EntitySpawnReason.COMMAND);
            g.setSilent(true);
            g.setBaby(baby);
            g.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x,2,z))));
            g.setOnGround(true);
            // Start with the downward velocity a standing animal normally has.
            // A zero-displacement first travel can lose onGround for one tick.
            g.setDeltaMovement(0,-.08,0);
            g.setYRot(0);
            g.setYBodyRot(0);
            g.setYHeadRot(0);
            helper.assertTrue(level.addFreshEntity(g),"giraffe on dry ground");
            return g;
        }

        void start() {
            helper.assertTrue(calf.lesson.canUse(),"calf can see and reach the falling scrap");
            calf.lesson.start();
            calf.lesson.tick();
            helper.assertTrue(cow.lessonTick()==0&&calf.lessonTick()==0,"same start time");
        }

        @Override public void close() {
            calf.lesson.stop();
            claims.release(overhead,BrowseHighGoal.LEAF,cow.getUUID());
            claims.release(tip,BrowseHighGoal.LEAF,calf.getUUID());
            cow.discard();
            calf.discard();
        }
    }

    @GameTest(maxTicks=80) public void calfCopiesWithoutAnotherMealOrClaim(GameTestHelper helper) {
        var tree=new Tree(helper,true);
        float initial=tree.calf.mind().hunger();
        helper.runAfterDelay(12,()->{
            helper.assertTrue(tree.cow.work()==Giraffe.Work.BROWSE_HIGH&&tree.calf.lessonTick()>=0
                    &&tree.cow.lessonTick()==tree.calf.lessonTick(),"one browse and one follower");
            helper.assertTrue(tree.claims.holders(tree.tip,BrowseHighGoal.LEAF,null,helper.getLevel().getGameTime())==0,
                    "no second leaf claim");
        });
        helper.runAfterDelay(57,()->{
            try(tree) {
                helper.assertTrue(tree.calf.lessonTick()<0&&tree.cow.lessonTick()<0,"both finish");
                helper.assertTrue(tree.calf.mind().ateAt()<0&&tree.calf.mind().hunger()==initial,"no second meal");
                helper.assertTrue(helper.getLevel().getBlockState(tree.tip).is(Blocks.ACACIA_LEAVES)
                        &&helper.getLevel().getBlockState(tree.overhead).is(Blocks.ACACIA_LEAVES),"foliage intact");
                helper.assertTrue(tree.claims.holders(tree.overhead,BrowseHighGoal.LEAF,null,helper.getLevel().getGameTime())==1,
                        "independent adult meal still holds its leaf");
                tree.cow.setBrowsing(false);
                tree.cow.setBrowsing(true);
                helper.assertFalse(tree.calf.lesson.canUse(),"no immediate replay");
            }
            helper.succeed();
        });
    }

    @GameTest public void alarmGrowthMovementOrLostLeafStopsBoth(GameTestHelper helper) {
        for(int test=0;test<7;test++) try(var tree=new Tree(helper,false)) {
            tree.cow.aiStep();
            tree.start();
            switch(test) {
                case 0 -> tree.cow.setAlarm(true);
                case 1 -> tree.calf.setAlarm(true);
                case 2 -> tree.calf.setBaby(false);
                case 3 -> tree.cow.setBrowsing(false);
                case 4 -> tree.calf.setInLoveTime(100);
                case 5 -> tree.calf.snapTo(tree.calf.position().add(.3,0,0));
                case 6 -> helper.setBlock(2,6,3,Blocks.AIR);
            }
            tree.calf.lesson.tick();
            helper.assertTrue(tree.cow.lessonTick()<0&&tree.calf.lessonTick()<0,"pair released "+test);
        }
        helper.succeed();
    }

    @GameTest public void drinksWallsAndReservedFoliageDoNotInviteACalf(GameTestHelper helper) {
        for(int test=0;test<3;test++) try(var tree=new Tree(helper,false)) {
            tree.cow.aiStep();
            if(test==0) {
                tree.cow.setBrowsing(false);
                tree.cow.setDoing(MobBehaviour.Doing.BROWSE);
            }
            if(test==1) helper.setBlock(2,5,2,Blocks.STONE);
            if(test==2) tree.claims.claim(tree.tip,BrowseHighGoal.LEAF,tree.calf.getUUID(),1,helper.getLevel().getGameTime());
            helper.assertFalse(tree.calf.lesson.canUse(),"ineligible crown "+test);
            if(test==1) helper.setBlock(2,5,2,Blocks.AIR);
        }
        helper.succeed();
    }
}
