package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.EggClock;

import static org.junit.jupiter.api.Assertions.*;

class CanaryScrapeChickTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void clutchMatchesCanaryAndYoungStayOnTheScrapeUntilFledging() {
        var kind=Canary.NESTING;
        assertEquals(BirdEggs.Species.CANARY,kind.species());
        assertEquals(BirdNestBlock.Kind.SCRAPE,kind.nest());
        assertEquals(kind.species().site(),kind.nest());
        assertFalse(kind.species().inHollow());
        assertTrue(Brood.pinned(EggClock.CHICK_AGE));
        assertFalse(Brood.pinned(Brood.FLIES_AT+1));
        var at=new BlockPos(-3,65,17);
        for(int rank=0;rank<4;rank++) {
            var point=Brood.pin(kind.nest(),at,null,null,0,rank).point();
            assertEquals(at,BlockPos.containing(point));
            assertEquals(65.125,point.y,1e-6);
        }
    }
}
