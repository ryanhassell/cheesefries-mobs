package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IceWormHabitatTests {
    @Test void fixedBiomesAndPlanetWeatherKeepDifferentTemperatureRules() {
        for(String biome:new String[]{"frozen_peaks","ice_spikes","deep_frozen_ocean","frozen_ocean"})
            assertTrue(VanillaHabitats.accepts("ice_worm",biome));
        assertFalse(VanillaHabitats.accepts("ice_worm","desert"));
        for(double fixed:new double[]{-22.5,7.5}) {
            assertTrue(IceWorm.openOnIce(true,18000,false,fixed));
            assertFalse(IceWorm.openOnIce(true,6000,false,fixed));
            assertTrue(IceWorm.openOnIce(true,6000,true,fixed));
            assertFalse(IceWorm.openOnIce(false,18000,false,fixed));
        }
        assertTrue(IceWorm.openOnIce(false,18000,false,-2));
        assertFalse(IceWorm.stays(true,false));
    }
}
