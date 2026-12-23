package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SnowCountryTests {
    @Test void stoatsRangeBeyondRocksAndGlaciers() {
        for(String biome:new String[]{"snowy_plains","snowy_taiga","grove","taiga","old_growth_pine_taiga",
                "old_growth_spruce_taiga","snowy_beach","snowy_slopes","windswept_hills","windswept_forest",
                "ice_spikes","frozen_peaks","jagged_peaks","glacier","ice_shelf","patterned_ground","thermokarst","@cold"})
            assertTrue(VanillaHabitats.accepts("stoat",biome),biome);
        for(String biome:new String[]{"plains","desert","savanna","jungle","badlands","warm_ocean","stony_peaks"})
            assertFalse(VanillaHabitats.accepts("stoat",biome),biome);
        assertTrue(SnowCountry.coldBiome(-.5F));
        assertTrue(SnowCountry.coldBiome(.25F));
        assertFalse(SnowCountry.coldBiome(.4F));
    }

    @Test void frostlingsUseFrozenWaterAndPolarIce() {
        for(String biome:new String[]{"frozen_river","frozen_ocean","deep_frozen_ocean","frozen_peaks","ice_shelf","glacier"})
            assertTrue(VanillaHabitats.accepts("frostling",biome),biome);
        for(String biome:new String[]{"taiga","jungle","river","ocean","@cold"})
            assertFalse(VanillaHabitats.accepts("frostling",biome),biome);
    }

    @Test void registrationAndCoatsFollowTheOrdinaryJournalConvention() {
        for(String id:new String[]{"stoat","frostling"}) {
            assertTrue(MoreFaunaContent.live(id));
        }
        int rare=0;
        for(int i=1;i<=1000;i++)if(RareCoat.present(new UUID(1,i)))rare++;
        assertEquals(1,rare);
    }
}
