package org.realisticworldgen.fabric;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Octopus;
import org.realisticworldgen.fabric.mob.Minds;
import static org.junit.jupiter.api.Assertions.*;

class HermitCrabAlarmTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void onlyStalkingAndTheStrikeArePredatory() {
        for(var mode:Octopus.Mode.values()) {
            boolean danger=switch(mode) {
                case HUNT, POUNCE->true;
                case REST, HOME, DEN, FRIGHT, JET, REACH->false;
            };
            assertEquals(danger,HermitCrab.huntingMode(mode),mode.name());
        }
        assertFalse(HermitCrab.huntingOctopus(null));
        assertFalse(Minds.SMALL_HUNTER_PATHS.contains("octopus"));
        assertEquals(HermitCrab.FRIGHTENED,Minds.HERMIT_CRAB.flight());
    }

    @Test void noShellOrMidSwapNeverStartsAWithdrawal() {
        for(var work:HermitCrab.Work.values()) {
            assertFalse(HermitCrab.canSeal(work,HermitCrab.NAKED,true,1));
            for(byte size=0;size<=HermitCrab.BIGGEST;size++) {
                assertEquals(work!=HermitCrab.Work.SWAP,HermitCrab.canSeal(work,size,true,1));
                assertFalse(HermitCrab.canSeal(work,size,false,1));
            }
        }
    }

    @Test void seeingAPredatorDoesNotExtendTheShellClosingRange() {
        var idle=HermitCrab.Work.WANDER;
        double edge=HermitCrab.FRIGHTENED*HermitCrab.FRIGHTENED;
        assertTrue(HermitCrab.canSeal(idle,(byte)1,true,edge));
        assertFalse(HermitCrab.canSeal(idle,(byte)1,true,Math.nextUp(edge)));
        assertFalse(HermitCrab.canSeal(idle,(byte)1,true,Octopus.HUNT_RANGE*Octopus.HUNT_RANGE));
    }
}
