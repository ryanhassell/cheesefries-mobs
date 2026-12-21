package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MountainGoatContactTests {
    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlyFollowingTheSameHigherFootholdCanPromptABleat() {
        var from=new BlockPos(-16,88,15);
        for(var direction:Direction.Plane.HORIZONTAL) {
            var next=from.relative(direction);
            assertTrue(MountainGoat.followsUp(from,next.above(),next.above(),0));
            assertFalse(MountainGoat.followsUp(from,next,next,1));
            assertFalse(MountainGoat.followsUp(from,next.below(),next.below(),1));
            assertFalse(MountainGoat.followsUp(from,next.above(2),next.above(2),1));
            assertFalse(MountainGoat.followsUp(from,next.above(),next.above().relative(direction),1));
        }
    }

    @Test void aMissingOrExpiredTrailIsSilent() {
        var from=new BlockPos(15,69,-17);
        var step=from.east().above();
        assertFalse(MountainGoat.followsUp(from,step,null,0));
        assertFalse(MountainGoat.followsUp(from,step,step,-1));
        assertTrue(MountainGoat.followsUp(from,step,step,63));
        assertFalse(MountainGoat.followsUp(from,step,step,64));
    }
}
