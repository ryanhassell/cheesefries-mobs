package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AardvarkForageTests {
    @Test void canMeetWithoutAMound() {
        for(var biome:new String[]{"savanna","savanna_plateau","windswept_savanna"}) {
            assertTrue(VanillaHabitats.accepts("termite",biome));
            assertTrue(VanillaHabitats.accepts("aardvark",biome));
        }
        assertFalse(VanillaHabitats.accepts("termite","ocean"));
        assertFalse(VanillaHabitats.accepts("aardvark","ocean"));
    }
    @Test void followOutboundButCommitOnlyOnAPause() {
        var random=net.minecraft.util.RandomSource.create(12);
        var plan=new TermiteWalk.Plan(14.5,70,14.5,347,random);
        TermiteWalk.Ground flat=(x,z,y)->70;
        assertFalse(AardvarkForage.canFollow(null,.7,false));
        assertTrue(AardvarkForage.canFollow(plan,9,false));
        assertFalse(AardvarkForage.canFollow(plan,9.01,false));
        assertFalse(AardvarkForage.canFollow(plan,.7,true));
        var end=plan.tick(14.5,70,14.5,flat,random);
        assertNotNull(end);
        plan.tick(end.x(),end.y(),end.z(),flat,random);
        assertTrue(AardvarkForage.canFollow(plan,.7,true));
        assertFalse(AardvarkForage.canFollow(plan,2,true));
        plan.goHome();
        assertFalse(AardvarkForage.canFollow(plan,.7,false));
        assertFalse(AardvarkForage.canFollow(plan,.7,true));
    }
    @Test void loweredSnoutOnly() {
        assertFalse(AardvarkForage.reaches(.66*.66));
        assertTrue(AardvarkForage.reaches(.67*.67));
        assertTrue(AardvarkForage.reaches(.83*.83));
        assertTrue(AardvarkForage.reaches(.98*.98));
        assertFalse(AardvarkForage.reaches(1));
        assertFalse(AardvarkForage.reaches(Double.NaN));
    }
}
