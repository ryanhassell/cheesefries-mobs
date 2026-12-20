package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;

public class AquaticBoundaryGameTests {
    private static Goal goal(Mob mob,String name) {
        return mob.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(g->g.getClass().getSimpleName().equals(name)).findFirst().orElseThrow();
    }

    @GameTest
    public void stockedMinnowsCanStartASchoolAndRespectTheCap(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(2,54,2));
        var fish=new ArrayList<Minnow>();
        try {
            level.setBlock(at,Blocks.WATER.defaultBlockState(),18);
            for(int i=0;i<=Minnow.SCHOOL_MAX;i++) {
                var member=SmallFaunaContent.MINNOW.create(level,EntitySpawnReason.NATURAL);
                fish.add(member);
                member.snapTo(Vec3.atBottomCenterOf(at).add(0,.3,0));
                member.setStocked(true);
                member.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
                helper.assertTrue(level.addFreshEntity(member),"stocked fish added");
                helper.assertTrue(member.isFollower()==(i>0&&i<Minnow.SCHOOL_MAX),"stocked member "+i);
            }
            var leader=fish.getFirst();
            helper.assertTrue(leader.hasFollowers()&&!leader.canBeFollowed(),"school at cap");
            leader.startle(3,3);
            leader.alertSchool(3,3);
            helper.assertFalse(leader.hasFollowers(),"scattered school disbands");
            for(var member:fish) helper.assertTrue(member.scattering()&&member.school()==0,"scatter stays loose");
            var newcomer=SmallFaunaContent.MINNOW.create(level,EntitySpawnReason.NATURAL);
            fish.add(newcomer);
            newcomer.snapTo(Vec3.atBottomCenterOf(at).add(0,.3,0));
            newcomer.setStocked(true);
            newcomer.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
            helper.assertFalse(newcomer.isFollower(),"a scattered fish cannot recruit a newcomer");
        } finally {
            for(var member:fish) member.discard();
            level.setBlock(at,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    @GameTest
    public void startledMinnowCanSwimFromRest(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,65,3));
        var fish=SmallFaunaContent.MINNOW.create(level,EntitySpawnReason.COMMAND);
        var pool=BlockPos.betweenClosed(at.offset(-3,0,-3),at.offset(3,0,3));
        try {
            for(var pos:pool) level.setBlock(pos,Blocks.WATER.defaultBlockState(),18);
            for(int i=0;i<16;i++) {
                fish.snapTo(Vec3.atBottomCenterOf(at).add(0,.3,0));
                fish.setNoAi(true);
                fish.tick();
                fish.setNoAi(false);
                fish.getNavigation().stop();
                fish.setDeltaMovement(Vec3.ZERO);
                fish.setSpeed(0);
                double angle=i*Math.PI/8;
                fish.startle(fish.getX()-Math.cos(angle),fish.getZ()-Math.sin(angle));
                var burst=goal(fish,"BurstGoal");
                helper.assertTrue(burst.canUse(),"fish is in open water");
                burst.start();
                burst.tick();
                fish.getNavigation().tick();
                fish.getMoveControl().tick();
                helper.assertTrue(fish.getSpeed()>0||fish.getDeltaMovement().horizontalDistanceSqr()>0,
                        "panic must propel an idle minnow");
                var path=fish.getNavigation().getPath();
                helper.assertTrue(path!=null&&path.getEndNode()!=null,"escape path");
                var end=path.getEndNode().asBlockPos();
                helper.assertTrue((end.getX()-at.getX())*Math.cos(angle)+(end.getZ()-at.getZ())*Math.sin(angle)>0,
                        "escape path leads away from the threat");
                burst.stop();
                helper.assertTrue(fish.getNavigation().isDone(),"no stale target after escape");
                for(int tick=0;tick<Minnow.SCATTER;tick++) fish.scatterTick();
            }
        } finally {
            fish.discard();
            for(var pos:pool) level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }
}
