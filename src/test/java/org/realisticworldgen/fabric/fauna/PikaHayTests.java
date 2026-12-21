package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SiteLedger;
import static org.junit.jupiter.api.Assertions.*;

class PikaHayTests {
    @BeforeAll static void boot() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    @Test void dryingAndExpiryUseTheOriginalLedgerClock() {
        var book=new SiteLedger();
        var pos=new BlockPos(-16,71,15);
        var hay=Blocks.LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT,4);
        long then=6200,end=then+Pika.CACHE_LIFE;
        assertTrue(book.schedule(pos,hay,Blocks.AIR.defaultBlockState(),end,"pika_hay"));
        var entry=book.reverts().getFirst();
        assertFalse(PikaHayGoal.ready(entry,then+119));
        assertTrue(PikaHayGoal.ready(entry,then+120));
        assertTrue(PikaHayGoal.ready(entry,end-1));
        assertFalse(PikaHayGoal.ready(entry,end));
        assertEquals(entry,book.reverts().getFirst());
    }
    @Test void rejectOtherSitesEvenWhenTheyLookLikeHay() {
        var hay=Blocks.LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT,4);
        var air=Blocks.AIR.defaultBlockState();
        assertFalse(PikaHayGoal.ready(new SiteLedger.Revert(0,hay,air,1000,"other"),0));
        assertFalse(PikaHayGoal.ready(new SiteLedger.Revert(0,hay,Blocks.STONE.defaultBlockState(),1000,"pika_hay"),0));
        assertFalse(PikaHayGoal.ready(new SiteLedger.Revert(0,Blocks.LEAF_LITTER.defaultBlockState(),air,1000,"pika_hay"),0));
        assertFalse(PikaHayGoal.ready(new SiteLedger.Revert(0,Blocks.SHORT_GRASS.defaultBlockState(),air,1000,"pika_hay"),0));
    }
}
