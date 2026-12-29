package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.CraterSnowGoal;
import org.realisticworldgen.fabric.mob.MineralLicks;

public class ReindeerSaltGameTests {
    @GameTest
    public void saltSurvivesAnAdjacentSnowCrater(GameTestHelper h) {
        var level=h.getLevel();
        var centre=h.absolutePos(new BlockPos(3,18,3));
        var rim=centre.east();
        var pile=WorldgenContent.SALT_PILE.defaultBlockState().setValue(SnowLayerBlock.LAYERS,4);
        h.assertTrue(level.isEmptyBlock(centre)&&level.isEmptyBlock(rim),"clear bank");
        try {
            level.setBlock(centre.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(rim.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(centre,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,4),18);
            level.setBlock(rim,pile,18);
            h.assertTrue(rim.equals(MineralLicks.nearest(level,centre,1,0,0)),"recognise real salt");
            CraterSnowGoal.crater(level,centre);
            h.assertTrue(level.isEmptyBlock(centre),"snow was scraped");
            h.assertTrue(level.getBlockState(rim)==pile,"crater thinned adjacent salt");
            for(int n=1;n<=8;n++)for(boolean wet:new boolean[]{false,true}) {
                var s=pile.setValue(SnowLayerBlock.LAYERS,n).setValue(SaltPileBlock.WATERLOGGED,wet);
                h.assertFalse(CraterSnowGoal.deep(s)||ReindeerSnowPaw.thin(s),"salt is not snow");
                for(int ring=0;ring<=2;ring++)
                    h.assertTrue(CraterSnowGoal.scraped(s,ring)==s,"salt retained");
            }
        } finally {
            for(var p:new BlockPos[]{centre,rim}) {
                level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
                level.setBlock(p.below(),Blocks.AIR.defaultBlockState(),18);
            }
        }
        h.succeed();
    }

    @GameTest
    public void quietAdultTastesOnlyReachableSalt(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,18,3));
        var pile=WorldgenContent.SALT_PILE.defaultBlockState();
        var deer=animal(h,at,false);
        var other=animal(h,at,false);
        var calf=animal(h,at,true);
        var salt=goal(deer);
        for(var p:BlockPos.betweenClosed(at.offset(-2,-1,-2),at.offset(2,2,2)))
            h.assertTrue(level.isEmptyBlock(p),"clear salt bank");
        try {
            for(var p:BlockPos.betweenClosed(at.offset(-2,-1,-2),at.offset(2,-1,2)))
                level.setBlock(p,Blocks.STONE.defaultBlockState(),18);
            level.setBlock(at,pile,18);
            h.assertFalse(goal(calf).canUse(),"out of calf reach");
            for(var s:new net.minecraft.world.level.block.state.BlockState[]{Blocks.SNOW.defaultBlockState(),
                    pile.setValue(SnowLayerBlock.LAYERS,2),pile.setValue(SaltPileBlock.WATERLOGGED,true)}) {
                level.setBlock(at,s,18);
                h.assertFalse(salt.canUse(),"snow, raised or drowned pile");
                deer.tickCount+=200;
            }
            level.setBlock(at,pile,18);
            level.setBlock(at.above(2),Blocks.STONE.defaultBlockState(),18);
            h.assertFalse(salt.canUse(),"rack blocked");
            level.setBlock(at.above(2),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(at.east(),pile,18);
            deer.tickCount+=200;
            deer.getGoalSelector().removeAllGoals(g->g!=salt);
            h.assertTrue(level.addFreshEntity(deer),"live adult");
            deer.setDeltaMovement(0,-.08,0);
            deer.getGoalSelector().tick();
            deer.aiStep();
            h.assertTrue(deer.lickingNow()&&deer.diggingNow()==0,"synced head without scraping");
            h.assertFalse(goal(other).canUse(),"lick occupied");
            level.setBlock(at,Blocks.AIR.defaultBlockState(),18);
            for(int i=0;i<5;i++)salt.tick();
            deer.aiStep();
            h.assertFalse(deer.lickingNow(),"stop on removal");
            level.setBlock(at.east(),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(at,pile,18);
            h.assertFalse(salt.canUse(),"no immediate repeat");
            other.tickCount+=200;
            var visit=goal(other);
            h.assertTrue(visit.canUse(),"claim released");
            visit.start();
            for(int i=0;i<ReindeerSaltGoal.DURATION;i++) {
                h.assertTrue(visit.canContinueToUse(),"finite visit");
                visit.tick();
                other.tickCount++;
            }
            h.assertFalse(visit.canContinueToUse(),"ends on time");
            visit.stop();
            h.assertFalse(visit.canUse(),"cooldown");
            other.tickCount+=ReindeerSaltGoal.COOLDOWN;
            h.assertTrue(visit.canUse(),"available later");
            visit.start();
            other.setAlarm(true);
            visit.tick();
            h.assertFalse(visit.tasting(),"alarm interrupts");
            h.assertTrue(level.getBlockState(at)==pile,"no salt consumed");
        } finally {
            for(var a:new Reindeer[]{deer,other,calf}) {
                goal(a).stop();
                a.discard();
            }
            level.setBlock(at.above(2),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(at.east(),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(at,Blocks.AIR.defaultBlockState(),18);
            for(var p:BlockPos.betweenClosed(at.offset(-2,-1,-2),at.offset(2,-1,2)))
                level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }

    private static Reindeer animal(GameTestHelper h,BlockPos at,boolean calf) {
        var deer=HerdContent.REINDEER.create(h.getLevel(),EntitySpawnReason.NATURAL);
        if(calf)deer.setBaby(true);
        deer.snapTo(Vec3.atBottomCenterOf(at).add(0,0,-ReindeerSaltGoal.REACH),0,0);
        deer.setYBodyRot(0);
        deer.setYHeadRot(0);
        deer.setOnGround(true);
        deer.tickCount=200;
        return deer;
    }

    private static ReindeerSaltGoal goal(Reindeer deer) {
        return deer.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(ReindeerSaltGoal.class::isInstance).map(ReindeerSaltGoal.class::cast).findFirst().orElseThrow();
    }
}
