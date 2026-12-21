package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RobinBerriesTests {
    @Test void aStandFacesTheBushWithoutPuttingFeetInThorns() {
        var bush=new BlockPos(15,65,-1);
        for(var side:Direction.Plane.HORIZONTAL) {
            var cell=bush.relative(side);
            var stand=RobinBerries.stand(bush,cell);
            assertTrue(RobinBerries.inReach(stand,bush,cell,.35,1));
            var forward=Vec3.atBottomCenterOf(bush).subtract(stand).normalize();
            assertFalse(RobinBerries.inReach(stand.add(forward.scale(.05)),bush,cell,.35,1));
            assertFalse(RobinBerries.inReach(stand.subtract(forward.scale(.27)),bush,cell,.35,1));
            assertFalse(RobinBerries.inReach(stand.subtract(forward.scale(.2)),bush,cell,.28,.8));
            assertFalse(RobinBerries.inReach(stand.add(0,.2,0),bush,cell,.35,1));
            assertFalse(RobinBerries.inReach(stand,bush,bush.relative(side.getOpposite()),.35,1));
        }
    }

    @Test void threeBitesAreFollowedByOneSwallow() {
        int bites=0,swallows=0;
        for(int i=-4;i<=(RobinBerries.DURATION+1)*4;i++) {
            float age=i/4F;
            float bite=RobinBerries.bite(age),swallow=RobinBerries.swallow(age);
            if(bite==1)bites++;
            if(swallow==1)swallows++;
            assertTrue(bite>=0&&swallow>=0&&bite+swallow<=1);
        }
        assertEquals(3,bites);
        assertEquals(1,swallows);
        assertEquals(1,RobinBerries.bite(RobinBerries.LAST_BITE));
    }
}
