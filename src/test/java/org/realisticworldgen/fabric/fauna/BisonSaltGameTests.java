package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.SaltPileBlock;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

/** A voluntary visit and an interrupted one on the same undisturbed layer. */
public class BisonSaltGameTests {
    @GameTest public void saltVisitYieldsBothPlacesToOtherVisitors(GameTestHelper helper) {
        var level=helper.getLevel();
        var face=helper.absolutePos(new BlockPos(3,24,3));
        var low=face.offset(-1,-1,-3);
        var high=face.offset(1,-1,1);
        for(var p:BlockPos.betweenClosed(low,high.above(3)))
            helper.assertTrue(level.isEmptyBlock(p),"expected a clear elevated test area");
        try {
            for(var p:BlockPos.betweenClosed(low,high))level.setBlock(p,Blocks.STONE.defaultBlockState(),18);
            var pile=SaigaRoute.Sites.registered(level).pile().defaultBlockState().setValue(SaltPileBlock.PLACED,true);
            level.setBlock(face,pile,18);
            checkInterruption(level,face);
            checkVisit(level,face);
            helper.assertTrue(level.getBlockState(face)==pile,"the player keeps the dry pile");
        } finally {
            level.setBlock(face,Blocks.AIR.defaultBlockState(),18);
            for(var p:BlockPos.betweenClosed(low,high))level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    static void checkVisit(ServerLevel level,BlockPos face) {
        var adult=new Bison(BisonContent.BISON,level);
        var start=Vec3.atBottomCenterOf(face.north(2));
        adult.snapTo(start);
        adult.setYRot(180);
        adult.setYHeadRot(180);
        adult.setYBodyRot(180);
        adult.setOnGround(true);
        adult.setDeltaMovement(0,-.0784,0);
        adult.tickCount=150;
        // Isolate the registered stroll from players or animals in neighbouring tests.
        adult.getGoalSelector().removeAllGoals(g->!(g instanceof WaterAvoidingRandomStrollGoal));
        var claims=Spots.Claims.of(level);
        var probe=new BisonSalt();
        boolean walked=false;
        int dips=0;
        try {
            for(int t=0;t<150;t++) {
                adult.tickCount++;
                adult.aiStep();
                if(adult.work()==Bison.Work.WALK)walked=true;
                if(adult.work()!=Bison.Work.LICK_PILE) {
                    if(dips>0)break;
                    continue;
                }
                if(!walked||adult.position().distanceTo(start)<.5
                        ||!face.equals(probe.contact(level,adult.position(),adult.yBodyRot,adult.getScale())))
                    throw new AssertionError("the head must reach the layer after walking");
                dips++;
            }
            if(dips!=BisonSalt.DURATION||claims.held(face,LooseSpots.LICK,level.getGameTime())
                    ||claims.held(face.north(),SaigaRoute.STAND,level.getGameTime()))
                throw new AssertionError("expected one full dip and both places free, got "+dips+" ticks");
        } finally {
            claims.releaseAll(adult.getUUID());
        }
    }

    static void checkInterruption(ServerLevel level,BlockPos face) {
        var adult=new Bison(BisonContent.BISON,level);
        adult.snapTo(Vec3.atBottomCenterOf(face.north(2)));
        adult.setOnGround(true);
        adult.tickCount=150;
        var goal=adult.getGoalSelector().getAvailableGoals().stream()
                .filter(g->g.getGoal() instanceof WaterAvoidingRandomStrollGoal).findFirst().orElseThrow();
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        var slot=face.north();
        class Interrupt extends Goal {
            boolean needed;
            Interrupt() {setFlags(EnumSet.of(Flag.MOVE));}
            @Override public boolean canUse() {return needed;}
            @Override public void start() {
                adult.getMoveControl().setWantedPosition(adult.getX()+1,adult.getY(),adult.getZ(),.6);
            }
        }
        var emergency=new Interrupt();
        var selector=new GoalSelector();
        selector.addGoal(1,emergency);
        selector.addGoal(goal.getPriority(),goal.getGoal());
        try {
            selector.tick();
            if(!claims.held(face,LooseSpots.LICK,now)||!claims.held(slot,SaigaRoute.STAND,now)
                    ||!adult.getMoveControl().hasWanted()||!adult.getNavigation().isDone())
                throw new AssertionError("expected a short step with both reservations and no path");
            emergency.needed=true;
            selector.tick();
            if(claims.held(face,LooseSpots.LICK,now)||claims.held(slot,SaigaRoute.STAND,now)
                    ||!adult.getMoveControl().hasWanted()||adult.getMoveControl().getWantedX()!=adult.getX()+1)
                throw new AssertionError("stale salt reservation or lost emergency order");
        } finally {
            selector.removeGoal(goal.getGoal());
            selector.removeGoal(emergency);
            claims.releaseAll(adult.getUUID());
        }
    }
}
