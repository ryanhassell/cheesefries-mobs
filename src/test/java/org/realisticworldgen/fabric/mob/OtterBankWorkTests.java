package org.realisticworldgen.fabric.mob;

import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OtterBankWorkTests {
    @Test void aNewLeadOrRiderStopsTheOtterBeforeHousingCanDetachIt() {
        assertTrue(OtterBank.independent(false,false,false));
        assertFalse(OtterBank.independent(true,false,false));
        assertFalse(OtterBank.independent(false,true,false));
        assertFalse(OtterBank.independent(false,false,true));
    }

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aRuleChangeOrStockedBodyProtectsTheBank() {
        assertTrue(OtterBank.mayAlter(false,true));
        assertFalse(OtterBank.mayAlter(false,false));
        assertFalse(OtterBank.mayAlter(true,true));
        assertFalse(OtterBank.mayAlter(true,false));
    }

    @Test void replaceableWaterSnowAndCropsAreNotTurf() {
        assertTrue(OtterBank.turf(Blocks.SHORT_GRASS.defaultBlockState()));
        assertTrue(OtterBank.turf(Blocks.FERN.defaultBlockState()));
        assertFalse(OtterBank.turf(Blocks.SNOW.defaultBlockState()));
        assertFalse(OtterBank.turf(Blocks.WHEAT.defaultBlockState()));
        assertFalse(OtterBank.turf(Blocks.WATER.defaultBlockState()));
        assertFalse(OtterBank.turf(Blocks.OAK_SAPLING.defaultBlockState()));
    }

    @Test void repeatedPathFailureReleasesBothFullAndHalfRateGoals() {
        for(int step:new int[]{1,2}) {
            var walk=new OtterBank.Approach();
            walk.begin(27);
            int attempts=0;
            for(int tick=27;tick<827;tick+=step) if(walk.tryPath(tick)) attempts++;
            assertEquals(20,attempts);
            assertTrue(walk.expired(427));
            walk.begin(827);
            assertTrue(walk.tryPath(827));
            assertFalse(walk.tryPath(828));
        }
    }
}
