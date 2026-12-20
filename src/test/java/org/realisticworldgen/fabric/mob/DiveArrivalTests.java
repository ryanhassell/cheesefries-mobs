package org.realisticworldgen.fabric.mob;

import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.DiveForageGoal.Stage.*;

class DiveArrivalTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void blockedDescentGoesUpEmptyInsteadOfFeedingRemotely() {
        assertEquals(DOWN,DiveForageGoal.descent(144,260));
        assertEquals(UP,DiveForageGoal.descent(144,261));
        assertEquals(WORK,DiveForageGoal.descent(.9,261));
    }

    @Test void aChangedFloorDisplacedDiverOrDrainedPoolCancelsTheBite() {
        var sand=Blocks.SAND.defaultBlockState();
        assertTrue(DiveForageGoal.canFinish(1,true,sand,sand));
        assertFalse(DiveForageGoal.canFinish(2,true,sand,sand));
        assertFalse(DiveForageGoal.canFinish(1,false,sand,sand));
        assertFalse(DiveForageGoal.canFinish(1,true,sand,Blocks.GLASS.defaultBlockState()));
    }
}
