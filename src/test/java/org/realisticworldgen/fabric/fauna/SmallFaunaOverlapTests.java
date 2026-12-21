package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.MobCategory;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.SmallFaunaStock.*;

class SmallFaunaOverlapTests {
    private static final BlockPos PEER=new BlockPos(8,64,-1);
    private static Species row(Spot spot,MobCategory category) {
        return new Species("test","test",category,Pool.SHARED,spot,null,null,null,8,4,1,4,8,32);
    }

    @Test void aSingleRiffleCellCannotHostBothDippers() {
        var pair=new Species("dipper","dipper",MobCategory.MISC,Pool.SHARED,Spot.LAND,
                null,null,null,2,2,2,2,8,32);
        assertTrue(pair.cells(List.of(PEER,PEER),2).isEmpty());
        assertEquals(List.of(PEER,PEER.east()),pair.cells(List.of(PEER,PEER.east()),2));
        assertEquals(List.of(PEER),pair.cells(List.of(PEER),1));
    }

    @Test void partialLandGroupsUseEachSiteOnceAndSchoolsCanStillShare() {
        var repeated=List.of(PEER,PEER.west(),PEER,PEER.west());
        for(var spot:List.of(Spot.LAND,Spot.BURROW))
            assertEquals(List.of(PEER,PEER.west()),row(spot,MobCategory.MISC).cells(repeated,4));
        assertEquals(repeated,row(Spot.WATER,MobCategory.MISC).cells(repeated,4));
    }

    @Test void fullLandSideRejectsOnlyCellsThatWouldOccupyIt() {
        var land=row(Spot.LAND,MobCategory.MISC);
        var full=new Counts(Map.of(),Map.of(Pool.SHARED,32),0,new int[]{0,32});
        assertFalse(Counts.fitsPeer(land,List.of(PEER.east(32)),PEER,()->full));
        assertTrue(Counts.fitsPeer(land,List.of(PEER.east(33)),PEER,()->fail("unrelated peer scanned")));
        assertTrue(Counts.fitsPeer(land,List.of(PEER.above(33)),PEER,()->fail("other elevation scanned")));
        assertTrue(Counts.fitsPeer(row(Spot.BED,MobCategory.MISC),List.of(PEER),PEER,()->full));
    }

    @Test void deepFishChargeTheWaterPoolButOnlyNearbyFishUseCategoryRoom() {
        var fish=row(Spot.BED,MobCategory.WATER_AMBIENT);
        var deep=PEER.below(75);
        var counts=new Counts(Map.of(),Map.of(Pool.SHARED,47),WA_ROOM,new int[]{47,0});
        assertFalse(Counts.fitsPeer(fish,List.of(PEER),PEER,()->counts));
        assertTrue(Counts.fitsPeer(fish,List.of(deep),PEER,()->counts));
        assertFalse(Counts.fitsPeer(fish,List.of(deep,deep),PEER,()->counts));
        assertTrue(Counts.fitsPeer(fish,List.of(deep,deep.east(33)),PEER,()->counts));
    }

    @Test void reserveRoomForBatsAtOverlappingEdges() {
        var row=row(Spot.LAND,MobCategory.AMBIENT);
        var last=new Counts(Map.of(),Map.of(),0,new int[2],AMB_ROOM-1);
        assertTrue(Counts.fitsPeer(row,List.of(PEER),PEER,()->last));
        assertFalse(Counts.fitsPeer(row,List.of(PEER,PEER.west(1)),PEER,()->last));
    }
}
