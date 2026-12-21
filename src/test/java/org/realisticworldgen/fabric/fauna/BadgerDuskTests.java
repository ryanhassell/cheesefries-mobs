package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SettGoal;

import static org.junit.jupiter.api.Assertions.*;

class BadgerDuskTests {
    @Test void aDayInTheSettLeadsToOneOpeningBeforeTheNightHunt() {
        var core=new SettGoal.Core(Badger.settRules(),RandomSource.create(46));
        var calm=new SettGoal.Mood(0,false);
        assertTrue(core.wantsIn(11000,calm,()->true));
        core.go();
        int rises=0;
        for(int t=11001;t<14000;t++) {
            boolean daylight=t<12300;
            core.tick(t,calm,true,()->daylight);
            if(core.takeEmerged()) {
                assertTrue(Badger.duskRise(t,core.underTicks()));
                assertEquals(0F,core.amount());
                assertFalse(core.takeEmerged());
                rises++;
            }
        }
        assertEquals(1,rises);
        assertTrue(Badger.SETT_GROOM_TICKS+Badger.MOUTH_DIG_MAX<400);
    }

    @Test void openingExcludesBriefShelterAndNighttimeReentry() {
        assertFalse(Badger.duskRise(12299,1200));
        assertTrue(Badger.duskRise(12300,40));
        assertFalse(Badger.duskRise(12300,39));
        assertTrue(Badger.duskRise(24000+12899,600));
        assertFalse(Badger.duskRise(12300+Badger.settRules().minUnder,600));
        assertFalse(Badger.duskRise(17800,4800));
    }
}
