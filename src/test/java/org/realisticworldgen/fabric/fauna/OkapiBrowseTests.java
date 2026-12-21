package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OkapiBrowseTests {
    @Test void theTipFindsTheLeafEvenOnADiagonalAcrossAChunkBoundary() {
        var at=new Vec3(15.5,64,-.5);
        for(int yaw=-180;yaw<=180;yaw+=5) {
            var site=OkapiBrowse.at(at,yaw,1);
            assertEquals(66,site.leaf().getY());
            assertEquals(23.45/16,site.contact().subtract(at).horizontalDistance(),.0001);
            assertTrue(site.aligned(at,1));
        }
        assertEquals(new BlockPos(16,66,0),OkapiBrowse.at(at,-45,1).leaf());
    }

    @Test void heightAndPositionMustStillMatchThePose() {
        var at=new Vec3(-.5,70,2.5);
        var point=OkapiBrowse.at(at,0,1);
        assertTrue(point.aligned(at.add(.02,0,0),1));
        assertFalse(point.aligned(at.add(.1,0,0),1));
        assertFalse(point.aligned(at,1.2F));
        var slab=at.add(0,.5,0);
        assertFalse(OkapiBrowse.at(slab,0,1).aligned(slab,1));
    }
}
