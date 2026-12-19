package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ButterflySiteTests {
    @Test void twoShortSamplesOrAnAbsentSpringDoNotMakeAPuddle() {
        assertFalse(ButterflySites.tail(null,null,3,0));
        assertFalse(ButterflySites.distal(new double[0],3,0));
        assertFalse(ButterflySites.distal(new double[]{0,0,3,0},3,0));
    }

    @Test void onlyPointsNearTheLastThirdOfTheTrailQualify() {
        double[] path={0.5,0.5, 3.5,0.5, 6.5,0.5, 9.5,0.5, 12.5,0.5, 15.5,0.5, 18.5,0.5};
        assertFalse(ButterflySites.distal(path,9,0));
        assertTrue(ButterflySites.distal(path,12,0));
        assertTrue(ButterflySites.distal(path,18,2));
        assertFalse(ButterflySites.distal(path,18,3));
    }

    @Test void anUpstreamSampleStillWinsWhenTheTailBendsBack() {
        double[] path={0.5,0.5, 3.5,0.5, 3.5,2.5, 0.5,2.5};
        assertFalse(ButterflySites.distal(path,0,0));
        assertTrue(ButterflySites.distal(path,0,2));
    }
}
