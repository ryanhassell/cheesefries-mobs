package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OpossumLitterTests {
    @Test void muzzleSearchUsesTheFacingBlockAcrossChunkEdges() {
        var feet=new Vec3(15.5,64,-.5);
        assertEquals(new BlockPos(15,64,0),OpossumLitter.nose(feet,0,1));
        assertEquals(new BlockPos(16,64,0),OpossumLitter.nose(feet,-45,1));
        assertEquals(new BlockPos(14,64,-1),OpossumLitter.nose(feet,90,1));
        assertEquals(new BlockPos(15,64,-2),OpossumLitter.nose(feet,180,1));
        assertEquals(new BlockPos(15,64,-1),OpossumLitter.nose(feet,-45,.8F));
    }

    @Test void delayedTrackingResumesInPlaceAndCannotReplayTheEnd() {
        long start=(1L<<35)+77;
        assertEquals(-1,OpossumLitter.elapsed(-1,2,0));
        assertEquals(-1,OpossumLitter.elapsed(start,start-1,.99F));
        assertEquals(0,OpossumLitter.elapsed(start,start,0));
        assertEquals(31.75F,OpossumLitter.elapsed(start,start+31,.75F));
        assertEquals(47.5F,OpossumLitter.elapsed(start,start+47,.5F));
        assertEquals(-1,OpossumLitter.elapsed(start,start+48,0));
    }
}
