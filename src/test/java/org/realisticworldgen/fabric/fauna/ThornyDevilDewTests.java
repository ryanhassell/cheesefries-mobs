package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThornyDevilDewTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void exposedVanillaDesertsUseTheSameDawnAcrossMidnight() {
        for(String biome:new String[]{"desert","badlands","eroded_badlands"}) {
            for(long clock:new long[]{-700,23300,23999,0,1799,24000})
                assertTrue(ThornyDevil.vanillaDew(clock,Level.OVERWORLD,biome));
            for(long clock:new long[]{-701,23299,1800,6000,18000,25800})
                assertFalse(ThornyDevil.vanillaDew(clock,Level.OVERWORLD,biome));
        }
    }

    @Test void sandOutsideTheNativeOverworldHabitatsDoesNotQualify() {
        for(String biome:new String[]{"plains","beach","wooded_badlands",null})
            assertFalse(ThornyDevil.vanillaDew(0,Level.OVERWORLD,biome));
        assertFalse(ThornyDevil.vanillaDew(0,Level.NETHER,"desert"));
        assertFalse(ThornyDevil.vanillaDew(0,Level.END,"desert"));
    }

    @Test void planetDawnStillRequiresCoolLiquidWater() {
        assertTrue(ThornyDevil.coolMorning(23300,.01));
        assertTrue(ThornyDevil.coolMorning(1799,19));
        assertFalse(ThornyDevil.coolMorning(1800,15));
        assertFalse(ThornyDevil.coolMorning(23299,15));
        for(double air:new double[]{-5,0,19.01,Double.NaN})
            assertFalse(ThornyDevil.coolMorning(0,air));
    }
}
