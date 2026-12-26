package org.realisticworldgen.fabric;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.CaveRivers;
import org.realisticworldgen.planet.RiverCaveFeatures;
import org.realisticworldgen.planet.RiverCaveHabitats;

import static org.junit.jupiter.api.Assertions.*;

class CaveOlmLakeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void lakeExcavationAddsStillWaterOutsideTheOldChannel() {
        var zone=RiverCaveHabitats.Zone.LARGE_LAKE_WATER;
        assertTrue(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.KEEP));
        assertTrue(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.WALL));
        assertFalse(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.WATER));
        assertFalse(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.FALLING));
        for(var dryOrFalling:RiverCaveFeatures.Block.values())
            if(dryOrFalling!=RiverCaveFeatures.Block.WATER)
                assertFalse(CaveOlm.stillChamber(zone,dryOrFalling,CaveRivers.Block.KEEP),dryOrFalling.name());
    }

    @Test void runningChannelsAndOtherCaveFeaturesNeverUseTheLakeFallback() {
        for(var zone:RiverCaveHabitats.Zone.values())
            if(zone!=RiverCaveHabitats.Zone.LARGE_LAKE_WATER)
                assertFalse(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.KEEP),zone.name());
    }
}
