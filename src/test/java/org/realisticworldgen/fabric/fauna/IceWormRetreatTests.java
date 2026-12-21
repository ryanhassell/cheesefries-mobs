package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IceWormRetreatTests {
    @Test void onlyEstablishedWormsRetreatOnClearDaylight() {
        int first=FlatSprite.CHECK_EVERY;
        assertFalse(IceWorm.daylightRetreat(first,true,false,23500,false,0));
        for(long clock:new long[]{23500,24000,34999}) {
            assertTrue(IceWorm.daylightRetreat(2*first,true,false,clock,false,0));
            assertFalse(IceWorm.daylightRetreat(2*first,true,false,clock,true,0));
            assertFalse(IceWorm.daylightRetreat(2*first,false,false,clock,false,0));
        }
        for(long clock:new long[]{11000,23499,35000})
            assertFalse(IceWorm.daylightRetreat(2*first,true,false,clock,false,0));
    }

    @Test void aFailedTemperatureCheckIsQuietButMappedVanillaIceIgnoresTemperature() {
        int age=2*FlatSprite.CHECK_EVERY;
        for(double air:new double[]{-7,5})
            assertTrue(IceWorm.daylightRetreat(age,true,false,6000,false,air));
        for(double air:new double[]{-7.01,5.01,Double.NaN}) {
            assertFalse(IceWorm.daylightRetreat(age,true,false,6000,false,air));
            assertTrue(IceWorm.daylightRetreat(age,true,true,6000,false,air));
            assertFalse(IceWorm.daylightRetreat(age,true,true,6000,true,air));
        }
    }
}
