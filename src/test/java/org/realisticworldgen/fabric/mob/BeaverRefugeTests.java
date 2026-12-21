package org.realisticworldgen.fabric.mob;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BeaverRefugeTests implements BeaverRefuge.Lodges {
    private final BlockPos vent=new BlockPos(-16,64,15);
    private final Vec3 home=Vec3.atCenterOf(vent);
    private final Vec3 hunter=home.add(8,0,0);
    private final BeaverRefuge refuge=new BeaverRefuge(this);
    private boolean loaded=true,resident=true;
    private int reads,visits;
    private static final double TAKE=ChaseFishGoal.TAKE;

    public void collect(int x,int z,int low,int high,List<BlockPos> found) {
        visits++;
        if(loaded&&x==(vent.getX()>>4)&&z==(vent.getZ()>>4)&&low<=vent.getY()&&high>=vent.getY()) found.add(vent);
    }
    public boolean occupied(BlockPos p) {
        reads++;
        assertEquals(vent,p);
        return loaded&&resident;
    }

    @Test void bothEndsRespectAnOccupiedVentEvenAcrossNegativeChunkEdges() {
        refuge.beginSearch();
        assertFalse(refuge.allows(0,hunter,home.add(0,0,6)));
        assertFalse(refuge.allows(0,home.add(6,0,0),hunter));
        assertTrue(refuge.allows(0,hunter,home.add(0,6.01,0)));
        assertTrue(refuge.allows(0,hunter,home.add(4,4,4)));
        assertEquals(2,reads,"only inside the sphere");
    }

    @Test void oneSurveyPerShoalAndLiveOccupancyDuringAChase() {
        resident=false;
        refuge.beginSearch();
        assertTrue(refuge.allows(10,hunter,home));
        int survey=visits;
        assertTrue(survey>0&&survey<=16);
        for(int i=0;i<40;i++) assertTrue(refuge.allows(10,hunter,home.add(0,0,i*.1)));
        assertFalse(refuge.interrupt(11,hunter,home,TAKE));
        resident=true;
        assertTrue(refuge.interrupt(12,hunter,home,TAKE));
        assertTrue(refuge.interrupt(13,home,hunter,TAKE));
        assertEquals(survey,visits);
        loaded=false;
        assertFalse(refuge.interrupt(14,hunter,home,TAKE));
        assertFalse(refuge.interrupt(20,hunter,home,TAKE));
        assertTrue(visits>survey,"bounded refresh after ten ticks");
    }

    @Test void aLodgeAppearingAtTheTakeCancelsEvenInsideTheCacheInterval() {
        loaded=false;
        assertTrue(refuge.allows(0,hunter,home));
        loaded=true;
        assertTrue(refuge.interrupt(1,home.add(1,0,0),home,TAKE));
        resident=false;
        assertFalse(refuge.interrupt(2,home.add(1,0,0),home,TAKE));
    }

    @Test void teleportDoesNotSurveyTheSpaceBetweenEndpoints() {
        assertTrue(refuge.interrupt(1,home.add(1000000,0,0),home,TAKE));
        assertTrue(visits<=8);
    }
}
