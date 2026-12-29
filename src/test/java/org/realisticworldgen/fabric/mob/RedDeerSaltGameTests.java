package org.realisticworldgen.fabric.mob;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.SaltPileBlock;
import org.realisticworldgen.fabric.fauna.RedDeer;
import org.realisticworldgen.fabric.fauna.RedDeerContent;

/** No partner to follow, but an accessible layer right beside the adult. */
public class RedDeerSaltGameTests {
    @GameTest public void waitingHindWalksToOneLayerAndLeavesItIntact(GameTestHelper helper) {
        bank(helper,true);
    }

    @GameTest public void alarmAndBreedingReleaseTheSaltStep(GameTestHelper helper) {
        bank(helper,false);
    }

    private static void bank(GameTestHelper helper,boolean visit) {
        var level=helper.getLevel();
        var face=helper.absolutePos(new BlockPos(3,20,3));
        var lo=face.offset(-1,-1,-2);
        var hi=face.offset(1,-1,1);
        for(var p:BlockPos.betweenClosed(lo,hi.above(3)))
            helper.assertTrue(level.isEmptyBlock(p),"clear elevated deer bank");
        var block=BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("realistic_worldgen","salt_pile"));
        var pile=block.defaultBlockState().setValue(SaltPileBlock.PLACED,true);
        try {
            for(var p:BlockPos.betweenClosed(lo,hi))level.setBlock(p,Blocks.STONE.defaultBlockState(),18);
            level.setBlock(face,pile,18);
            verify(level,face,visit);
            helper.assertTrue(level.getBlockState(face)==pile,"the player keeps the salt");
        } finally {
            level.setBlock(face,Blocks.AIR.defaultBlockState(),18);
            for(var p:BlockPos.betweenClosed(lo,hi))level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    private static RedDeer waiting(ServerLevel level,BlockPos face,boolean stag) {
        var deer=new RedDeer(RedDeerContent.RED_DEER,level);
        deer.setMale(stag);
        deer.snapTo(Vec3.atBottomCenterOf(face.north(2)),0,0);
        deer.setYHeadRot(0);
        deer.setYBodyRot(0);
        deer.setOnGround(true);
        deer.setDeltaMovement(0,-.0784,0);
        deer.tickCount=150;
        deer.getRandom().setSeed(99);
        var mind=deer.mind();
        mind.ate(null);
        mind.drank(null);
        mind.lonely=.4F; // Eight sense pulses without company. Keep this independent of the server clock.
        mind.weigh(deer,level.getGameTime());
        if(!mind.wants(Mind.Need.COMPANY))throw new AssertionError("expected an isolated, sated deer");
        // Exercise the installed priority-seven goal away from unrelated tests and observers.
        deer.getGoalSelector().removeAllGoals(g->!(g instanceof WaterAvoidingRandomStrollGoal));
        return deer;
    }

    public static void verify(ServerLevel level,BlockPos face,boolean visit) {
        var claims=Spots.Claims.of(level);
        int initial=claims.size();
        if(visit) {
            var deer=waiting(level,face,false);
            int count=0;
            try {
                for(int t=0;t<220;t++) {
                    deer.tickCount++;
                    deer.aiStep();
                    if(!deer.getNavigation().isDone())throw new AssertionError("expected direct steering");
                    if(deer.work()!=RedDeer.Work.LICK) {
                        if(count>0)break;
                        continue;
                    }
                    if(deer.phase()!=.25F||deer.position().distanceTo(Vec3.atBottomCenterOf(face).add(0,0,-1.16))>.071
                            ||!claims.held(face,LooseSpots.LICK,level.getGameTime()))
                        throw new AssertionError("expected contact with the single dry layer");
                    count++;
                }
                if(count!=96||claims.size()!=initial)throw new AssertionError("unfinished visit, lick ticks "+count);
            } finally {
                claims.releaseAll(deer.getUUID());
            }
            return;
        }
        for(boolean alarm:new boolean[]{true,false})for(boolean replace:new boolean[]{true,false}) {
            var deer=waiting(level,face,true);
            var goal=deer.getGoalSelector().getAvailableGoals().iterator().next().getGoal();
            var move=deer.getMoveControl();
            try {
                if(!goal.canUse()||!goal.requiresUpdateEveryTick())throw new AssertionError("expected salt visit");
                goal.start();
                goal.tick();
                if(claims.size()!=initial+2||!move.hasWanted())throw new AssertionError("expected two reservations and a step");
                if(alarm)deer.setAlarm(true);
                else deer.setInLoveTime(200);
                if(replace)move.setWantedPosition(deer.getX()+1,deer.getY(),deer.getZ(),1);
                if(goal.canContinueToUse())throw new AssertionError("salt must yield");
                goal.stop();
                if(claims.size()!=initial||move.hasWanted()!=replace||replace&&move.getWantedX()!=deer.getX()+1)
                    throw new AssertionError("stale reservation or incorrect movement order");
            } finally {
                claims.releaseAll(deer.getUUID());
            }
        }
    }
}
