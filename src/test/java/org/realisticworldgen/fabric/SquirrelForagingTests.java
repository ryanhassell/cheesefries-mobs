package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.mob.FaceMemory;
import org.realisticworldgen.fabric.wood.TreeHollowBlock.Held;
import org.realisticworldgen.fabric.wood.Wood;

import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Squirrel.Errand.*;

class SquirrelForagingTests {
    @Test void aFamiliarHandOnlyGetsTheGreetingOutsideFlightRange() {
        var faces=new FaceMemory();
        var visitor=new UUID(0,1);
        var stranger=new UUID(0,2);
        faces.befriend(visitor,100,200);
        assertFalse(Squirrel.recognizesOffer(faces,stranger,101,16));
        assertFalse(Squirrel.recognizesOffer(faces,visitor,101,3.5*3.5));
        assertTrue(Squirrel.recognizesOffer(faces,visitor,101,16));
        assertTrue(Squirrel.recognizesOffer(faces,visitor,199,36));
        assertFalse(Squirrel.recognizesOffer(faces,visitor,199,36.1));
        assertFalse(Squirrel.recognizesOffer(faces,visitor,200,16));
        faces.befriend(visitor,201,300);
        faces.grudge(visitor,400);
        assertFalse(Squirrel.recognizesOffer(faces,visitor,202,16));
    }

    @Test void cacheTripsRequireTheExactCellIncludingAfterDisplacement() {
        var spot=new BlockPos(24,72,-16);
        for(var job:new Squirrel.Errand[]{CACHE,RECOVER,PILFER}) {
            var held=job==CACHE?Wood.Nut.ACORN:null;
            assertEquals(0,job.accuracy());
            assertTrue(Squirrel.digHere(job,spot,spot,held));
            assertFalse(Squirrel.digHere(job,spot.east(),spot,held));
            assertFalse(Squirrel.digHere(job,spot.above(),spot,held));
            assertFalse(Squirrel.digHere(job,spot.north(14),spot,held));
            assertFalse(Squirrel.digHere(job,spot,spot,held==null?Wood.Nut.CONE:null));
        }
        assertEquals(1,FLEE.accuracy());
        assertFalse(Squirrel.digHere(NONE,spot,spot,null));
    }

    @Test void hoardingProtectsDepositsAndKeepsTheNutOnARefusedWrite() {
        var natural=BirdEggs.HOLE_DEFAULT;
        // The hollow uses this existing species value for a single item put in by a player.
        var deposited=BirdEggs.Species.HUMMINGBIRD;
        assertFalse(Squirrel.hoard(Held.FEATHER,deposited,Wood.Nut.ACORN,next->fail("player deposit")));
        assertFalse(Squirrel.hoard(Held.GEM,natural,Wood.Nut.CONE,next->fail("hidden find")));
        assertFalse(Squirrel.hoard(Held.EMPTY,natural,Wood.Nut.ACORN,next->false));
        assertTrue(Squirrel.hoard(Held.FEATHER,natural,Wood.Nut.ACORN,next->next==Held.NUTS));
        assertTrue(Squirrel.hoard(Held.CHIPS,natural,Wood.Nut.CONE,next->next==Held.CONES));
    }

    @Test void noNeighbourSubstitutionOrFreeFoodWhenRemovalFails() {
        var target=BlockPos.ZERO;
        var ground=new java.util.HashMap<BlockPos,Wood.Nut>();
        ground.put(target.west(),Wood.Nut.ACORN);
        assertNull(Squirrel.unearth(target,ground::get,pos->fail("no target to dig")));
        ground.put(target,Wood.Nut.CONE);
        assertNull(Squirrel.unearth(target,ground::get,pos->false));
        assertEquals(2,ground.size());
        assertEquals(Wood.Nut.CONE,Squirrel.unearth(target,ground::get,pos->ground.remove(pos)!=null));
        assertNull(Squirrel.unearth(target,ground::get,pos->fail("already dug")));
        assertEquals(Wood.Nut.ACORN,ground.get(target.west()));
    }

    @Test void anUnreachableSourceLeavesOtherFoodAvailableAndCanBeRetried() {
        var at=new BlockPos(-1,60,19);
        var miss=new Squirrel.MissedFood();
        miss.mark(at,800);
        miss.mark(at.north(),850);
        assertTrue(miss.skip(at,999));
        assertFalse(miss.skip(at.south(),820));
        assertFalse(miss.skip(at,1000));
        assertTrue(miss.skip(at.north(),1000));
    }

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void protectedFoodAndHungryAdultsEatBeforeConsideringACache() {
        assertTrue(Squirrel.mealFirst(false,0,true));
        assertTrue(Squirrel.mealFirst(false,400,false));
        assertFalse(Squirrel.mealFirst(false,400,true),"fed adult can still store a crop");
        assertFalse(Squirrel.mealFirst(true,0,true),"juvenile priorities stay unchanged");
    }

    @Test void onlyUnstockedForagersCanAlterWoodlandWithTheRuleOn() {
        assertTrue(Squirrel.mayChangeWoodland(false,true));
        assertFalse(Squirrel.mayChangeWoodland(true,true));
        assertFalse(Squirrel.mayChangeWoodland(true,false));
        assertFalse(Squirrel.mayChangeWoodland(false,false));
    }

    @Test void besideTreeGetsFirstLookEvenWhenWideSearchMisses() {
        var here=new BlockPos(-16,74,31);
        var trunk=here.offset(1,0,0);
        var random=RandomSource.create(847L);
        for(int i=0;i<20;i++) {
            var probe=here.offset(random.nextInt(29)-14,0,random.nextInt(29)-14);
            assertNotEquals(trunk,probe,"control seed has no hit in the old wide search");
        }
        assertEquals(trunk,Squirrel.besideTrunk(here,cell->cell.equals(trunk)?trunk:null));
        var higher=here.offset(-1,1,-1);
        assertEquals(higher,Squirrel.besideTrunk(here,cell->cell.equals(higher)?higher:null));
    }

    @Test void searchSkipsInvalidTreesAndFitsOneVerticalProbe() {
        var seen=new HashSet<BlockPos>();
        assertNull(Squirrel.besideTrunk(BlockPos.ZERO,cell->{
            assertTrue(seen.add(cell.immutable()),"duplicate probe");
            assertTrue(cell.getY()==0||cell.getY()==1);
            assertEquals(1,Math.max(Math.abs(cell.getX()),Math.abs(cell.getZ())));
            return null;
        }));
        assertEquals(16,seen.size());
    }
}
