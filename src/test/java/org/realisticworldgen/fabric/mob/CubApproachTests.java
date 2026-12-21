package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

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

    @Test void littermatesWithIdenticalOldSlotPicksReserveDifferentNooks() {
        var mother=new BlockPos(-32,79,45);
        var room=Set.of(mother.west(),mother.north(),mother.south());
        var claims=new Spots.Claims();
        for(int i=0;i<3;i++) {
            var cub=new UUID(0,i*3L);
            assertEquals(0,Math.floorMod(cub.hashCode(),DenGoal.SPOT_SLOTS));
            var bed=DenGoal.reserveCubSpot(mother,claims,cub,100,room::contains);
            assertEquals(switch(i) {case 0->mother.west();case 1->mother.north();default->mother.south();},bed);
        }
        assertNull(DenGoal.reserveCubSpot(mother,claims,new UUID(0,9),101,room::contains));
    }

    @Test void abandonedClaimsExpireAndActiveWalksStayExclusive() {
        var mother=new BlockPos(15,70,15);
        var only=mother.east();
        var claims=new Spots.Claims();
        var first=new UUID(0,1);
        var second=new UUID(0,2);
        assertNull(DenGoal.reserveCubSpot(mother,claims,first,0,mother::equals));
        assertEquals(only,DenGoal.reserveCubSpot(mother,claims,first,0,only::equals));
        assertTrue(claims.refresh(only,LooseSpots.CAVE,first,100));
        assertNull(DenGoal.reserveCubSpot(mother,claims,second,Spots.CLAIM_TTL+1,only::equals));
        long expired=100+Spots.CLAIM_TTL+1;
        assertEquals(only,DenGoal.reserveCubSpot(mother,claims,second,expired,only::equals));
        claims.release(only,LooseSpots.CAVE,first);
        assertTrue(claims.refresh(only,LooseSpots.CAVE,second,expired));
        claims.release(only,LooseSpots.CAVE,second);
        assertEquals(only,DenGoal.reserveCubSpot(mother,claims,first,expired,only::equals));
    }

    @Test void onlyCurlUpWithFourFeetInsideTheBed() {
        var bed=new BlockPos(-15,64,-1);
        var centre=Vec3.atBottomCenterOf(bed);
        assertTrue(DenGoal.inCubBed(centre,bed,true));
        assertTrue(DenGoal.inCubBed(centre.add(-.10,0,.04),bed,true));
        assertFalse(DenGoal.inCubBed(centre,bed,false));
        for(var wrong:new Vec3[]{centre.add(0,-1,0),centre.add(0,1,0),centre.add(0,0,.89),centre.add(.13,0,0)}) {
            assertTrue(Spots.arrived(wrong,centre,.9));
            assertFalse(DenGoal.inCubBed(wrong,bed,true));
        }
    }
}
