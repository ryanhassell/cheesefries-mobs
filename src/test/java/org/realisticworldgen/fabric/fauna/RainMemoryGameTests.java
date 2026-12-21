package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Recently wet ground is shared, and stays at the shower when players move. */
public class RainMemoryGameTests {
    @GameTest(skyAccess=true)
    public void thornyDevilLosesItsDrinkWhenTheSourceIsDisturbed(GameTestHelper helper) {
        var level=helper.getLevel();
        var sand=new BlockPos(3,2,3);
        var pool=sand.east();
        helper.setBlock(sand.below(),Blocks.STONE);
        helper.setBlock(pool.below(),Blocks.STONE);
        helper.setBlock(sand.west(2),Blocks.STONE);
        for(var dir:Direction.Plane.HORIZONTAL)helper.setBlock(pool.relative(dir),Blocks.STONE);
        helper.setBlock(sand,Blocks.RED_SAND);
        helper.setBlock(pool,Blocks.WATER);
        var lizard=ThornyDevilContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var walker=helper.makeMockPlayer(GameType.SURVIVAL);
        var shore=Vec3.atBottomCenterOf(helper.absolutePos(sand.west(2).above()));
        walker.snapTo(shore);
        walker.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.BUCKET));
        lizard.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(sand.above())));
        var drink=lizard.getGoalSelector().getAvailableGoals().stream().filter(g->g.getPriority()==2)
                .findFirst().orElseThrow().getGoal();
        try {
            helper.assertTrue(level.addFreshEntity(walker),"survival walker in the level");
            walker.setOnGround(true);
            for(int i=0;i<2;i++) {lizard.tickCount++;lizard.aiStep();}
            helper.assertTrue(lizard.onGround()&&walker.onGround()&&!walker.isCreative(),"grounded on bank");
            lizard.tickCount+=30;
            lizard.setHealth(4);
            helper.assertTrue(drink.canUse(),"quiet source beside sand");
            drink.start();
            for(int i=0;i<15;i++)drink.tick();
            helper.assertTrue(lizard.progress()==15,"beads advancing while watched");
            walker.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(pool)));
            walker.setOnGround(true);
            helper.assertFalse(drink.canContinueToUse(),"wading stops this drink");
            drink.stop();
            helper.assertTrue(lizard.progress()==0&&lizard.getHealth()==4,"no partial healing");
            walker.snapTo(shore);
            walker.setOnGround(true);
            lizard.tickCount+=49;
            helper.assertFalse(drink.canUse(),"interruption cooldown");
            lizard.tickCount++;
            helper.assertTrue(drink.canUse(),"quiet again");
            drink.start();
            for(int i=0;i<66;i++)drink.tick();
            helper.assertTrue(lizard.getHealth()==5&&walker.getMainHandItem().is(Items.BUCKET)
                    &&level.getBlockState(helper.absolutePos(sand)).is(Blocks.RED_SAND)
                    &&level.getBlockState(helper.absolutePos(pool)).getFluidState().isSource(),"one sip leaves the bank intact");
        } finally {
            drink.stop();
            walker.discard();
            lizard.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void localRainStaysAtTheShower(GameTestHelper helper) {
        var level=helper.getLevel();
        var observer=helper.makeMockServerPlayerInLevel();
        var visitor=helper.makeMockServerPlayerInLevel();
        var at=helper.absolutePos(new BlockPos(4,42,4));
        var away=at.east(60);
        float rain=level.getRainLevel(1F);
        var old=level.getBlockState(at.below());
        // GameTest may choose a desert or snowy biome. Use a genuine rainy plains column.
        var plains=level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        var restore=new java.util.ArrayList<Runnable>();
        try {
            for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
                var chunk=level.getChunk((at.getX()>>4)+x,(at.getZ()>>4)+z);
                for(int y=chunk.getSectionIndex(at.getY()-6);y<=chunk.getSectionIndex(at.getY()+10);y++) {
                    var section=chunk.getSection(y);
                    var original=section.copy();
                    restore.add(()->section.fillBiome(original::getBiome,0,0,0));
                    section.fillBiome((a,b,c)->plains,0,0,0);
                }
            }
            level.environmentAttributes().invalidateTickCache();
            level.setBlockAndUpdate(at.below(),Blocks.GRASS_BLOCK.defaultBlockState());
            observer.snapTo(at,0,0);
            level.setRainLevel(1);
            WormRain.observe(level,observer.getUUID(),at);
            level.setRainLevel(0);
            helper.assertTrue(WormRain.natural(level,at),"fixture saw a real shower on soil");
            observer.snapTo(away,0,0);
            visitor.snapTo(at,0,0);
            boolean local=WormRain.wet(level,at);
            boolean distant=WormRain.wet(level,away);
            helper.assertTrue(local&&!distant,"shower should stay on the original patch, wet here="+local+", wet after travel="+distant);
            helper.assertTrue(WormRain.wet(level,at.east(48)),"rain patch includes its boundary");
            helper.assertFalse(WormRain.wet(level,at.east(49)),"dry beyond recorded rain patch");
            WormRain.forget(observer.getUUID());
            helper.assertFalse(WormRain.wet(level,at),"disconnect removes the last observation");
            helper.succeed();
        } finally {
            WormRain.forget(observer.getUUID());
            WormRain.forget(visitor.getUUID());
            level.setBlockAndUpdate(at.below(),old);
            level.setRainLevel(rain);
            restore.forEach(Runnable::run);
            level.environmentAttributes().invalidateTickCache();
        }
    }
}
