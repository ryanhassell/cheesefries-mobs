package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.RandomSource;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.LevelClock;
import org.realisticworldgen.fabric.bird.NestLedger;
import org.realisticworldgen.fabric.mob.EggRaidGoal;
import org.realisticworldgen.fabric.bird.BirdNestBlock;

public class OstrichBroodGameTests {
    private static Ostrich parent(GameTestHelper h,BlockPos p,boolean male) {
        var bird=OstrichContent.OSTRICH.create(h.getLevel(),EntitySpawnReason.COMMAND);
        bird.snapTo(Vec3.atBottomCenterOf(p));
        bird.setMale(male);
        bird.setOnGround(true);
        bird.setDeltaMovement(0,-.0784,0);
        // Isolate the posture from random strolls in this one server turn.
        bird.getGoalSelector().removeAllGoals(g->true);
        h.assertTrue(h.getLevel().addFreshEntity(bird),"adult added");
        return bird;
    }

    private static void family(GameTestHelper h,boolean night,boolean occupied) {
        var level=h.getLevel();
        var clock=level.getDefaultClockTime();
        var middle=new BlockPos(3,2,3);
        var site=h.absolutePos(middle);
        for(int x=-1;x<=1;x++) h.setBlock(middle.offset(x,-1,0),Blocks.GRASS_BLOCK);
        if(occupied) h.setBlock(middle,BirdContent.BIRD_NEST.defaultBlockState()
                .setValue(BirdNestBlock.KIND,BirdNestBlock.Kind.SCRAPE).setValue(BirdNestBlock.EGGS,2));
        var before=level.getBlockState(site);
        var hen=parent(h,h.absolutePos(middle.west()),false);
        var cock=parent(h,h.absolutePos(middle.east()),true);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var hand=InteractionHand.MAIN_HAND;
        try {
            h.setTime(night?18000:6000);
            player.setShiftKeyDown(true);
            player.setItemInHand(hand,new ItemStack(Items.WHEAT_SEEDS,3));
            WildlifeCourtship.offer(player,hand,hen);
            WildlifeCourtship.offer(player,hand,cock);
            h.assertTrue(WildlifeCourtship.birth(level,cock,hen),"successful seed courtship");
            h.assertFalse(WildlifeCourtship.birth(level,hen,cock),"single birth");
            h.assertTrue(player.getItemInHand(hand).getCount()==1&&hen.getAge()==6000&&cock.getAge()==6000,"one meal per adult");
            var young=level.getEntitiesOfClass(Ostrich.class,new AABB(site).inflate(2),Ostrich::isBaby);
            h.assertTrue(young.size()==1&&level.getBlockState(site)==before,"one chick and intact ground");
            var chick=young.getFirst();
            var sitter=night?cock:hen;
            var other=night?hen:cock;
            sitter.aiStep();
            other.aiStep();
            h.assertTrue(other.work()!=Ostrich.Work.SIT_NEST,"only one sitter");
            if(occupied) {
                h.assertTrue(chick.blockPosition().equals(cock.blockPosition())&&sitter.work()!=Ostrich.Work.SIT_NEST,
                        "leave an existing clutch alone");
            } else {
                h.assertTrue(chick.blockPosition().equals(site)&&sitter.work()==Ostrich.Work.SIT_NEST,"sit beside the chick");
                chick.discard();
                sitter.aiStep();
                h.assertTrue(sitter.work()!=Ostrich.Work.SIT_NEST,"leave when chick is gone");
            }
        } finally {
            h.setTime(clock);
        }
        h.succeed();
    }

    @GameTest public void wildHenGuardsScrapeAndBlockedEggsWait(GameTestHelper h) {
        var level=h.getLevel();
        long clock=level.getDefaultClockTime();
        var middle=new BlockPos(3,2,3);
        var site=h.absolutePos(middle);
        var clutch=BirdContent.BIRD_NEST.defaultBlockState().setValue(BirdNestBlock.KIND,BirdNestBlock.Kind.SCRAPE)
                .setValue(BirdNestBlock.SPECIES,BirdEggs.Species.OSTRICH).setValue(BirdNestBlock.EGGS,2);
        h.setBlock(middle.below(),Blocks.GRASS_BLOCK);
        h.setBlock(middle.west().below(),Blocks.GRASS_BLOCK);
        h.setBlock(middle,clutch);
        var hen=OstrichContent.OSTRICH.create(level,EntitySpawnReason.NATURAL);
        try {
            h.setTime(6000);
            NestLedger.touch(level,site);
            hen.snapTo(Vec3.atBottomCenterOf(h.absolutePos(middle.west())));
            hen.finalizeSpawn(level,level.getCurrentDifficultyAt(site),EntitySpawnReason.NATURAL,null);
            hen.setMale(false);
            hen.setOnGround(true);
            hen.setDeltaMovement(0,-.0784,0);
            hen.getGoalSelector().removeAllGoals(g->!(g instanceof OstrichScrapeGoal));
            h.assertTrue(level.addFreshEntity(hen),"hen added");
            hen.aiStep();
            h.assertTrue(hen.work()==Ostrich.Work.SIT_NEST&&EggRaidGoal.parentSitting(level,site),"seated beside eggs");
            h.assertFalse(BirdNestBlock.crushes(clutch,level,hen),"adult does not crush own species");
            h.assertTrue(BirdNestBlock.crushes(clutch.setValue(BirdNestBlock.SPECIES,BirdEggs.Species.DUCK),level,hen)
                    ==level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING),"other eggs unchanged");
            hen.hurtTime=4;
            hen.aiStep();
            h.assertFalse(EggRaidGoal.parentSitting(level,site),"disturbance ends protection");
            hen.discard();
            for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) h.setBlock(middle.relative(dir),Blocks.STONE);
            var rng=RandomSource.create(847);
            for(int i=0;i<300;i++) LevelClock.tick(level,site,level.getBlockState(site),rng);
            h.assertTrue(level.getBlockState(site)==clutch.setValue(BirdNestBlock.HATCH,2),"blocked hatch waits intact");
            h.setBlock(middle,Blocks.AIR);
            LevelClock.tick(level,site,clutch,rng);
            h.assertTrue(level.getBlockState(site).isAir(),"stale clock cannot restore the nest");
        } finally {
            NestLedger.of(level).remove(site);
            h.setTime(clock);
        }
        h.succeed();
    }

    @GameTest public void henSettlesByDay(GameTestHelper h) {family(h,false,false);}
    @GameTest public void cockSettlesAtNight(GameTestHelper h) {family(h,true,false);}
    @GameTest public void ostrichesSpareExistingClutches(GameTestHelper h) {family(h,false,true);}
}
