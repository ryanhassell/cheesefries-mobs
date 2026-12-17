package org.realisticworldgen.fabric;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.FishTheShallowsGoal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Which pool a fishing bear goes to: the densest school, not the nearest water. */
class FishTheShallowsStationTests {
    @Test void theDensestSchoolWinsOverALoneFishNearer() {
        // One fish beside the bear at x=0, a school of five at the foot of a fall 18 blocks off.
        var points=List.of(new Vec3(0,0,0),new Vec3(18,0,0),new Vec3(19,0,1),new Vec3(17,0,-1),new Vec3(18,1,2),new Vec3(20,0,0));
        int pick=FishTheShallowsGoal.densest(points,FishTheShallowsGoal.SCHOOL);
        assertTrue(pick>=1,"The bear was sent to the lone fish beside it instead of the school: index "+pick);
    }
    @Test void noFishMeansNoAnchor() {
        assertEquals(-1,FishTheShallowsGoal.densest(List.of(),FishTheShallowsGoal.SCHOOL));
    }
    @Test void aSchoolIsMeasuredInBlocksNotInIndexes() {
        var points=List.of(new Vec3(0,0,0),new Vec3(30,0,0),new Vec3(31,0,0));
        assertEquals(1,FishTheShallowsGoal.densest(points,FishTheShallowsGoal.SCHOOL));
    }
    @Test void aSchoolInSightForbidsTheFishlessRapidFallback() {
        assertFalse(FishTheShallowsGoal.fallbackAllowed(FishTheShallowsGoal.MIN_SCHOOL),"fell back to a fishless rapid with a school in sight");
        assertFalse(FishTheShallowsGoal.fallbackAllowed(9));
        assertTrue(FishTheShallowsGoal.fallbackAllowed(0));
        assertTrue(FishTheShallowsGoal.fallbackAllowed(FishTheShallowsGoal.MIN_SCHOOL-1),"a lone fish in a lake blocked every rapid");
    }
    @Test void aStationMustPutTheSchoolWithinTheActualStrikeSphere() {
        var bank=new net.minecraft.core.BlockPos(0,64,0);
        var close=java.util.List.of(new net.minecraft.world.phys.Vec3(3.5,63,.5));
        var deep=java.util.List.of(new net.minecraft.world.phys.Vec3(3.5,61,.5));
        assertTrue(FishTheShallowsGoal.canStrikeFrom(close,bank,false));
        assertFalse(FishTheShallowsGoal.canStrikeFrom(close,bank,true));
        assertFalse(FishTheShallowsGoal.canStrikeFrom(deep,bank,false));
    }
}
