package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/** Recently wet ground is shared, and stays at the shower when players move. */
public class RainMemoryGameTests {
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
                    restore.add(()->section.fillBiomesFromNoise(original::getNoiseBiome,0,0,0));
                    section.fillBiomesFromNoise((a,b,c)->plains,0,0,0);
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
