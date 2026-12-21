package org.realisticworldgen.fabric.fauna;

import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.HotSprings;

import static org.junit.jupiter.api.Assertions.*;

class ButterflyMarginTests {
    private static final BlockPos RIM=new BlockPos(-16,67,8);
    private static final BlockPos WATER=new BlockPos(-17,66,8);

    private static long column(int x,int z) {return ((long)x<<32)^(z&0xffffffffL);}

    private static HotSprings.Pool pool(boolean bead) {
        return new HotSprings.Pool(0,-17,8,66,1.1,
                new long[]{column(-18,8),column(-17,8),column(-17,9)},
                new long[]{column(-16,7),column(-16,8)},-19,-16,7,10,bead);
    }

    private static HotSprings.Group group(double climate) {
        return new HotSprings.Group(1,0,-23,8,.8,.5,null,climate,66,List.of(pool(true)),
                new double[]{-23.5,8.5,-21.5,8.5,-19.5,8.5,-17.5,8.5,-15.5,8.5},-24,-15,6,11,5);
    }

    @Test void onlyWarmDownstreamSitesQualify() {
        assertTrue(ButterflySites.warmTail(group(1),-16,8));
        assertFalse(ButterflySites.warmTail(group(-1),-16,8));
        assertFalse(ButterflySites.warmTail(group(1),-22,8));
        assertFalse(ButterflySites.warmTail(null,-16,8));
    }

    @Test void lowAndRaisedLipsTouchTheSameSourceAcrossAChunkBoundary() {
        var bead=pool(true);
        assertTrue(ButterflySites.touchesWater(bead,RIM,WATER::equals));
        assertTrue(ButterflySites.touchesWater(bead,RIM.above(),WATER::equals));
        assertFalse(ButterflySites.touchesWater(bead,RIM.below(),p->true));
        assertFalse(ButterflySites.touchesWater(bead,RIM.above(2),p->true));
        assertFalse(ButterflySites.touchesWater(pool(false),RIM,p->true));
        assertFalse(ButterflySites.touchesWater(bead,RIM.north(),p->true));
        assertFalse(ButterflySites.touchesWater(bead,RIM.east(),p->true));
    }

    @Test void drainingTheBeadBreaksContactEvenIfANeighbouringPondRemains() {
        var bead=pool(true);
        var pond=RIM.east().below();
        assertTrue(ButterflySites.touchesWater(bead,RIM,p->p.equals(WATER)||p.equals(pond)));
        assertFalse(ButterflySites.touchesWater(bead,RIM,pond::equals));
        assertFalse(ButterflySites.touchesWater(bead,RIM,p->false));
        assertTrue(ButterflySites.Patch.TRAIL.wet(null,RIM));
    }
}
