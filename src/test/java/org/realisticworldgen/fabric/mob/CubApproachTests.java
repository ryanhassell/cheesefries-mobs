package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CubApproachTests {
    @Test void idlePathJustOutsideTheSideBedNeedsSteering() {
        var mother=new BlockPos(-5207,110,2777);
        var bed=DenGoal.chooseSpot(mother,2,p->p.getY()==110);
        assertEquals(mother.south(),bed);
        var stuck=new Vec3(-5208.734875,110,2778.294447);
        assertFalse(BlockPos.containing(stuck).closerThan(bed,DenGoal.IN));
        assertTrue(DenGoal.finishApproach(stuck,bed,true,true));
        assertFalse(DenGoal.finishApproach(stuck,bed,false,true));
        assertFalse(DenGoal.finishApproach(stuck,bed,true,false));
        assertFalse(DenGoal.finishApproach(stuck.add(0,1,0),bed,true,true));
        assertFalse(DenGoal.finishApproach(stuck.add(-2,0,0),bed,true,true));
    }
}
