package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.CraterSnowGoal;

/** One patch of pasture through bare grass, first snow, deeper cover and thaw. */
public class ReindeerPastureGameTests {
    @GameTest
    public void reindeerTestTheFirstDustingOverGrass(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,18,3));
        for(int d=-1;d<=1;d++)h.assertTrue(level.isEmptyBlock(at.above(d)),"clear pasture");
        var soil=at.below();
        try {
            level.setBlock(soil,Blocks.GRASS_BLOCK.defaultBlockState(),18);
            for(boolean calf:new boolean[]{false,true}) {
                level.setBlock(at,Blocks.SHORT_GRASS.defaultBlockState(),18);
                h.assertFalse(eligible(h,at,calf),"bare grass");
                level.setBlock(at,Blocks.SNOW.defaultBlockState(),18);
                h.assertTrue(eligible(h,at,calf),"bare-ground dusting control");
                level.setBlock(at,Blocks.SHORT_GRASS.defaultBlockState(),18);
                h.assertTrue(SnowloggedVegetationBlock.placeOrSet(level,at,1,18),"first snow");
                h.assertTrue(eligible(h,at,calf),"first dusting over grass must invite a scrape");
                sweep(h,at,calf);
                h.assertTrue(level.getBlockState(at).is(Blocks.SHORT_GRASS)&&!eligible(h,at,calf),"bare again");
                h.assertTrue(SnowloggedVegetationBlock.placePowderOrSet(level,at,1,18)&&eligible(h,at,calf),"light powder");
                h.assertTrue(SnowloggedVegetationBlock.placePowderOrSet(level,at,2,18)&&!eligible(h,at,calf),"second layer");
                h.assertTrue(SnowloggedVegetationBlock.restore(level,at,18),"powder thaws");
            }
            var tall=Blocks.TALL_GRASS.defaultBlockState();
            level.setBlock(at,tall,18);
            level.setBlock(at.above(),tall.setValue(SnowloggedVegetationBlock.HALF,DoubleBlockHalf.UPPER),18);
            h.assertTrue(SnowloggedVegetationBlock.placePowderOrSet(level,at,9,18),"deep pair");
            h.assertFalse(eligible(h,at,false)||eligible(h,at.above(),false),"no pawing deep base or ninth layer");
            h.assertTrue(SnowloggedVegetationBlock.placeOrSet(level,at,1,18)&&eligible(h,at,false),"paired grass");
            level.setBlock(at.above(),Blocks.AIR.defaultBlockState(),18);
            h.assertFalse(eligible(h,at,false),"a torn plant has no cue");
            level.setBlock(at,Blocks.POPPY.defaultBlockState(),18);
            h.assertTrue(SnowloggedVegetationBlock.placeOrSet(level,at,1,18)&&!eligible(h,at,false),"flower stays quiet");
            h.assertTrue(level.getBlockState(soil).is(Blocks.GRASS_BLOCK),"pasture still intact");
        } finally {
            for(int d=1;d>=-1;d--)level.setBlock(at.above(d),Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }

    private static Reindeer animal(GameTestHelper h,BlockPos at,boolean calf) {
        var deer=HerdContent.REINDEER.create(h.getLevel(),EntitySpawnReason.NATURAL);
        if(calf)deer.setBaby(true);
        // Put the working hoof over this cell, with the animal standing on its soil.
        var foot=ReindeerSnowPaw.hoof(Vec3.ZERO,0,calf);
        deer.snapTo(Vec3.atBottomCenterOf(at).add(-foot.x,0,.25-foot.z),0,0);
        deer.setYBodyRot(0);
        deer.setOnGround(true);
        deer.tickCount=200;
        return deer;
    }

    private static ReindeerSnowPaw paw(Reindeer deer) {
        return deer.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(ReindeerSnowPaw.class::isInstance).map(ReindeerSnowPaw.class::cast).findFirst().orElseThrow();
    }

    private static boolean eligible(GameTestHelper h,BlockPos at,boolean calf) {
        var deer=animal(h,at,calf);
        try {return paw(deer).canUse();}
        finally {deer.discard();}
    }

    private static void sweep(GameTestHelper h,BlockPos at,boolean calf) {
        var level=h.getLevel();
        var state=level.getBlockState(at);
        h.assertFalse(CraterSnowGoal.deep(state)||CraterSnowGoal.isSnowLayer(state),"outside terrain edits");
        var deer=animal(h,at,calf);
        try {
            var goal=paw(deer);
            deer.getGoalSelector().removeAllGoals(g->g!=goal);
            h.assertTrue(level.addFreshEntity(deer),"live grazer");
            for(int t=0;t<ReindeerSnowPaw.LOWER;t++)deer.getGoalSelector().tick();
            deer.aiStep();
            h.assertTrue(deer.diggingNow()==1&&goal.phase()==-ReindeerSnowPaw.LOWER,"full synced sweep");
            h.assertTrue(level.getBlockState(at)==state,"scraping preserved the plant and snow");
            h.assertTrue(SnowloggedVegetationBlock.restore(level,at,18),"spring thaw");
            goal.tick();
            deer.aiStep();
            h.assertTrue(goal.phase()==0&&deer.diggingNow()==0,"thaw interrupts at the next scrape check");
        } finally {deer.discard();}
    }
}
