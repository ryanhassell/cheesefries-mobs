package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.season.SeasonCoat.Coat;

import static org.junit.jupiter.api.Assertions.*;

/** MF-G0k: {@link CoatCamo#spotRange}, the four ranges of G0.md 1.4. Revert proof: return 16 always and every still case but
 *  mismatched fails. */
class CoatCamoTests {
    @Test void movingIsSeenFromSixteenInEveryCoatOnEveryGround() {
        for(var coat:Coat.values()) for(boolean snow:new boolean[] {false,true})
            assertEquals(16,CoatCamo.spotRange(coat,snow,true),coat+" snow="+snow);
    }
    @Test void stillAndMatchedIsSeenFromFour() {
        assertEquals(4,CoatCamo.spotRange(Coat.WINTER,true,false),"white on snow");
        assertEquals(4,CoatCamo.spotRange(Coat.SUMMER,false,false),"brown on bare ground");
    }
    @Test void stillInMoultIsSeenFromEightOnEitherGround() {
        assertEquals(8,CoatCamo.spotRange(Coat.MOULT,true,false));
        assertEquals(8,CoatCamo.spotRange(Coat.MOULT,false,false));
    }
    @Test void stillAndMismatchedIsSeenFromSixteen() {
        assertEquals(16,CoatCamo.spotRange(Coat.WINTER,false,false),"white on bare ground");
        assertEquals(16,CoatCamo.spotRange(Coat.SUMMER,true,false),"brown on snow");
    }
    @Test void aStillWinterHareOnSnowAtSixIsRefusedAndAtThreeIsNot() {
        double r=CoatCamo.spotRange(Coat.WINTER,true,false);
        assertTrue(6>r,"a hunter's filter (distance beyond spot range) drops it at 6");
        assertFalse(3>r,"but not at 3");
    }
}
