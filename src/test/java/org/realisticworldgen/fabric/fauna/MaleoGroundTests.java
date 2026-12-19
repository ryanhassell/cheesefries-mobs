package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MaleoGroundTests {
    @Test void aMissingSpringNeverOffersASite() {
        assertFalse(MaleoGround.site(null,5394,-3280));
    }
    @Test void samplesStayInsideTheirOwnChunkOnBothSidesOfZero() {
        for(int x=-256;x<=256;x+=8)for(int z=-256;z<=256;z+=8) {
            var at=MaleoGround.sample(847,x,z);
            assertEquals(at,MaleoGround.sample(847,x,z));
            assertTrue(at.getX()-x>=2&&at.getX()-x<=5);
            assertTrue(at.getZ()-z>=2&&at.getZ()-z<=5);
            assertEquals(x>>4,at.getX()>>4);
            assertEquals(z>>4,at.getZ()>>4);
        }
    }
}
