package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Mind.Need;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.ElephantSprayGoal.*;

class ElephantSprayTests {
    @Test void rememberedWaterIsNotAnUnusedFreshDrink() {
        var feet=new Vec3(.5,64,.5);
        assertTrue(fresh(100,-1,100));
        assertTrue(fresh(100,-1,100+FRESH));
        assertFalse(fresh(-1,-1,0));
        assertFalse(fresh(101,-1,100));
        assertFalse(fresh(100,100,120));
        assertFalse(fresh(100,-1,101+FRESH));
        assertTrue(nearBank(feet,new BlockPos(0,63,2)));
        assertFalse(nearBank(feet,new BlockPos(0,63,4)));
        assertFalse(nearBank(feet,new BlockPos(0,66,1)));
        assertFalse(nearBank(feet,null));
    }

    @Test void gameTestMemoryPicksTheIntendedWaterCellBeforeLookingElsewhere() {
        var source=new BlockPos(1,1,2);
        var memory=new Spots.Area(Vec3.atCenterOf(source),Mind.MEMORY_RADIUS);
        assertEquals(java.util.List.of(source),memory.sample(RandomSource.create(38),2,1,source::equals));
    }

    @Test void imitationHasADelayAndCannotBeReplayedLater() {
        var lesson=new Lesson(new UUID(2,3),2000);
        assertFalse(lesson.recent(2000));
        assertFalse(lesson.recent(2000+WAIT-1));
        assertTrue(lesson.recent(2000+WAIT));
        assertTrue(lesson.recent(2000+REMEMBER));
        assertFalse(lesson.recent(2001+REMEMBER));
        assertTrue(COOLDOWN>DURATION+FRESH+REMEMBER);
    }

    @Test void fearFootingAndOtherJobsVetoBothAges() {
        assertTrue(free(true,true,false,Need.NONE,Doing.IDLE));
        assertFalse(free(false,true,false,Need.NONE,Doing.IDLE));
        assertFalse(free(true,false,false,Need.NONE,Doing.IDLE));
        assertFalse(free(true,true,true,Need.NONE,Doing.IDLE));
        for(var need:new Need[]{Need.THIRST,Need.SAFETY,Need.REST})
            assertFalse(free(true,true,false,need,Doing.IDLE));
        for(var action:Doing.values()) if(action!=Doing.IDLE)
            assertFalse(free(true,true,false,Need.NONE,action));
    }

    @Test void calfOnlyDipsWhereItsOwnTipCanReachTheWater() {
        Vec3 from=new Vec3(.5,64,.5);
        for(int angle:new int[]{0,90,180,-90}) {
            var water=BlockPos.containing(from.add(forward(angle).scale(SCOOP)).add(0,-.15,0));
            Float yaw=scoop(from,angle+180,water::equals);
            assertNotNull(yaw);
            assertEquals(water,BlockPos.containing(from.add(forward(yaw).scale(SCOOP)).add(0,-.15,0)));
        }
        assertNull(scoop(from,0,c->c.getZ()==2));
        assertNull(scoop(from.add(0,.5,0),0,c->true));
        assertNull(scoop(from,0,c->false));
        var edge=new Vec3(.5,64,.18);
        assertNotEquals(dipCell(edge,0),dipCell(edge.add(0,0,-.02),0));
    }

    @Test void aWetCenterDoesNotPermitTheRestOfTheTrunkToCrossDirt() {
        var water=new BlockPos(0,63,1);
        var edge=new Vec3(.5,64,.18);
        assertEquals(water,dipCell(edge,0));
        assertNull(scoop(edge,0,water::equals),"bottom rear corner would cross the bank");
        assertNotNull(scoop(edge,0,c->c.equals(water)||c.equals(water.north())));
        assertEquals(-30F,scoop(new Vec3(.04,64,.5),0,water::equals),"rotate off the side edge");
        var far=new Vec3(.5,64,1.05);
        assertEquals(water,dipCell(far,0));
        assertNull(scoop(far,0,water::equals),"extended tip on the far bank");
        var centered=new Vec3(.5,64,.5);
        assertEquals(water,dipCell(centered,30));
        assertEquals(0F,scoop(centered,30,water::equals),"try another bearing before imitating dry");
    }

    @Test void smallShiftsOrLostWaterCanInvalidateTheSameTipCell() {
        var near=new Vec3(.5,64,.32);
        var moved=near.add(0,0,-.04);
        var water=dipCell(near,0);
        assertEquals(water,dipCell(moved,0));
        assertTrue(fitsWater(near,0,water::equals));
        assertTrue(fitsWater(moved,0,c->c.equals(water)||c.equals(water.north())));
        assertFalse(fitsWater(moved,0,water::equals));
    }

    @Test void dropsTravelBackOverTheAnimalsOwnHead() {
        var feet=new Vec3(2,63,-2);
        for(int yaw:new int[]{-180,-45,0,90,132}) for(boolean calf:new boolean[]{false,true}) {
            double last=Double.MAX_VALUE;
            double scale=calf?1:1.15;
            for(int t=JET;t<=LAST;t++) {
                var p=jet(calf,scale,feet,yaw,(t-JET)/(double)(LAST-JET)).subtract(feet);
                double reach=p.dot(forward(yaw));
                assertTrue(reach>0&&reach<last);
                assertTrue(p.y>(calf?.9:2.65)*scale&&p.y<(calf?1.35:4.0)*scale);
                last=reach;
            }
        }
    }
}
