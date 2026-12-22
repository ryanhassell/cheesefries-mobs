package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.ForageTrips;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.HeronRun.*;

class HeronRunTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final UUID FISH=new UUID(2,1),SCHOOLMATE=new UUID(2,2);
    private static final UUID BIRD=new UUID(1,1),OTHER=new UUID(1,2);
    private static final BlockPos HOME=new BlockPos(3,10,5),LEAP=HOME.east(8),SHELF=LEAP.west();
    private static final Vec3 FROM=Vec3.atBottomCenterOf(HOME),TO=Vec3.atBottomCenterOf(SHELF);
    private final Spots.Claims cells=new Spots.Claims();
    private final HeronRun visit=new HeronRun();
    private final Map<BlockPos,Block> changes=new HashMap<>();
    private int missing=Integer.MAX_VALUE,reads;
    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hashCode"->System.identityHashCode(proxy);
                case "equals"->args[0]==proxy;
                case "getMinY"->-64;
                case "getHeight"->384;
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"read beyond the loaded channel");
                    reads++;
                    Block bed=p.getY()<10?Blocks.STONE:p.getY()==10?Blocks.WATER:Blocks.AIR;
                    yield changes.getOrDefault(p,bed).defaultBlockState();
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    @AfterEach void clear() {SalmonRunHotspots.clear(river);}

    private void leaps(BlockPos where,int count) {
        for(int i=0;i<count;i++) SalmonRunHotspots.record(river,10+i,where,SalmonRunHotspots.Kind.STEP);
    }
    private Site find(long now) {return visit.find(river,FROM,cells,BIRD,now);}
    private void start() {
        leaps(LEAP,3);
        var site=find(20);
        assertEquals(new Site(LEAP,SHELF),site);
        assertTrue(visit.begin(site,cells,BIRD,20));
    }

    @Test void onlyRepeatedLocalLeapsStartAVisitAndADrySearchWaits() {
        leaps(LEAP,2);
        leaps(LEAP.north(5),1);
        assertNull(find(20));
        leaps(LEAP,1);
        assertNull(find(20+SCAN-1));
        assertEquals(0,reads);
        assertEquals(SHELF,find(20+SCAN).stand());
    }

    @Test void oldLeapsAndNeighbouringLevelsAreIgnored() {
        for(int i=0;i<3;i++) SalmonRunHotspots.record(cells,10+i,LEAP,SalmonRunHotspots.Kind.ROCK);
        try {
            assertNull(find(20));
            leaps(LEAP,3);
            assertNull(find(10+SalmonRunHotspots.WINDOW));
            assertEquals(0,reads);
        } finally {SalmonRunHotspots.clear(cells);}
    }

    @Test void aSchoolmateAndAnonymousCuesCanDrawTheBirdButCannotConfirmContact() {
        var fish=LEAP.above();
        leaps(LEAP,3);
        assertNotNull(find(12));
        assertFalse(breach(river,SHELF,fish,12,FISH));
        assertFalse(breach(river,SHELF,fish,12,null));
        SalmonRunHotspots.record(river,12,LEAP,SalmonRunHotspots.Kind.STEP,SCHOOLMATE);
        assertFalse(breach(river,SHELF,fish,12,FISH));
        assertTrue(breach(river,SHELF,fish,12,SCHOOLMATE));
        SalmonRunHotspots.record(river,12,LEAP,SalmonRunHotspots.Kind.STEP,FISH);
        assertTrue(breach(river,SHELF,fish,12,FISH));
        assertTrue(breach(river,SHELF,fish,12,SCHOOLMATE));
        SalmonRunHotspots.record(river,23,LEAP,SalmonRunHotspots.Kind.STEP,SCHOOLMATE);
        assertFalse(breach(river,SHELF,fish,23,FISH));
    }

    @Test void aLeapDuringTheStrikeCanBeCaughtButAnOldStationCannot() {
        SalmonRunHotspots.record(river,12,LEAP,SalmonRunHotspots.Kind.STEP,FISH);
        var fish=LEAP.east().above();
        assertFalse(breach(river,SHELF,fish,9,FISH));
        assertTrue(breach(river,SHELF,fish,12+Heron.STRIKE_TICKS,FISH));
        assertFalse(breach(river,SHELF,fish,13+Heron.STRIKE_TICKS,FISH));
        assertFalse(breach(river,LEAP.east(2),LEAP.east(3).above(),12,FISH));
        assertTrue(breach(river,SHELF,LEAP.above(2),12,FISH));
        changes.put(LEAP.above(),Blocks.ICE);
        assertFalse(breach(river,SHELF,LEAP.above(2),12,FISH));
        changes.put(LEAP,Blocks.STONE);
        changes.remove(LEAP.above());
        assertFalse(breach(river,SHELF,LEAP.above(),12,FISH));
    }

    @Test void noBreachThroughAnUnloadedBank() {
        var edge=new BlockPos(15,10,5);
        SalmonRunHotspots.record(river,12,edge,SalmonRunHotspots.Kind.STEP,FISH);
        missing=1;
        assertFalse(breach(river,edge,edge.east().above(),12,FISH));
        assertEquals(0,reads);
    }

    @Test void rangeIncludesTwentyBlocksButNoMore() {
        leaps(HOME.east(21),3);
        assertNull(find(20));
        assertEquals(0,reads);
        leaps(HOME.east(20),3);
        assertEquals(HOME.east(19),find(120).stand());
    }

    @Test void theBirdWadesToTheRunThenWatchesWithoutSwimmingIntoThePool() {
        changes.put(LEAP.below(),Blocks.WATER);
        start();
        Vec3 p=FROM,v=Vec3.ZERO;
        int feet=0;
        long t=20;
        while(t<20+WALK) {
            assertTrue(visit.advance(river,p,t));
            if(visit.watching()) break;
            v=wade(p,TO,v);
            assertTrue(v.x>0&&v.x<=.075&&v.z==0);
            p=p.add(v);
            feet++;
            t++;
        }
        assertTrue(visit.watching());
        assertTrue(feet>=88&&feet<105);
        assertEquals(SHELF,BlockPos.containing(p));
        assertTrue(p.distanceTo(Vec3.atCenterOf(LEAP))<Heron.STRIKE_REACH);
        assertTrue(visit.advance(river,p,t+WATCH-1));
        assertFalse(visit.advance(river,p,t+WATCH));
        visit.end();
        assertFalse(visit.due(20+REST-1));
        assertTrue(visit.due(20+REST));
    }

    @Test void hardBottomAndOpenAirAreRequiredAndAnExtraDeepPoolIsLeftAlone() {
        leaps(LEAP,3);
        for(var p:BlockPos.betweenClosed(LEAP.offset(-2,0,-2),LEAP.offset(2,0,2)))
            changes.put(p.below(),Blocks.WATER);
        assertNull(find(20));
        changes.put(SHELF.below(),Blocks.STONE);
        changes.put(SHELF.above(),Blocks.ICE);
        assertNull(find(120));
        changes.put(SHELF.above(),Blocks.WATER);
        assertNull(find(220));
        changes.remove(SHELF.above());
        assertNull(find(320),"the final gap is still too deep to cross");
        changes.remove(SHELF.west().below());
        assertEquals(SHELF,find(420).stand());
    }

    @Test void aWallDryGapOrDeepTrenchAcrossTheWalkPreventsDeparture() {
        leaps(LEAP,3);
        var cut=HOME.east(4);
        for(int z=-2;z<=2;z++) changes.put(cut.offset(0,0,z),Blocks.STONE);
        assertNull(find(20));
        for(int z=-2;z<=2;z++) changes.put(cut.offset(0,0,z),Blocks.AIR);
        assertNull(find(120));
        changes.clear();
        for(int z=-2;z<=2;z++) changes.put(cut.below().offset(0,0,z),Blocks.WATER);
        assertNull(find(220));
    }

    @Test void theNextShelfIsReachableWhenADeepCutIsolatesTheNearest() {
        var splash=HOME.offset(6,0,2);
        leaps(splash,3);
        assertEquals(splash.west(),find(20).stand());
        changes.put(splash.west(2).below(),Blocks.WATER);
        var alternate=find(120);
        assertNotNull(alternate);
        assertEquals(splash.north(),alternate.stand());
    }

    @Test void theBirdCannotCutItsShoulderThroughABlockCorner() {
        var diagonal=HOME.offset(7,0,6);
        leaps(diagonal,3);
        assertNotNull(find(20));
        changes.put(HOME.east(),Blocks.STONE);
        assertNull(find(120));
    }

    @Test void movingHazardsStopTheWalkAndTheWatch() {
        start();
        assertTrue(visit.advance(river,FROM,20));
        changes.put(HOME.east().above(),Blocks.STONE);
        assertFalse(visit.advance(river,FROM,21));
        visit.end();
        changes.clear();
        assertTrue(visit.begin(find(620),cells,BIRD,620));
        assertTrue(visit.advance(river,TO,620));
        changes.put(SHELF,Blocks.AIR);
        assertFalse(visit.advance(river,TO,621));
    }

    @Test void aDrainedOrFrozenLeapColumnDoesNotDrawABird() {
        leaps(LEAP,3);
        changes.put(LEAP,Blocks.AIR);
        assertNull(find(20));
        changes.put(LEAP,Blocks.WATER);
        changes.put(LEAP.above(),Blocks.ICE);
        assertNull(find(120));
    }

    @Test void theRunCanStopDuringTheApproachAndAStalledVisitTimesOut() {
        start();
        assertTrue(visit.advance(river,FROM,20));
        assertFalse(visit.advance(river,FROM,20+WALK));
        visit.end();
        long now=10+SalmonRunHotspots.WINDOW-10;
        assertTrue(visit.begin(find(now),cells,BIRD,now));
        assertTrue(visit.advance(river,FROM,now));
        assertFalse(visit.advance(river,FROM,now+20));
    }

    @Test void noChunkReadsBeyondEitherBankEvenWhenAChunkDisappears() {
        missing=1;
        leaps(HOME.east(15),3);
        assertNull(find(20));
        assertEquals(0,reads);
        missing=Integer.MAX_VALUE;
        assertTrue(visit.begin(find(120),cells,BIRD,120));
        assertTrue(visit.advance(river,FROM,120));
        missing=1;
        assertFalse(visit.advance(river,FROM,140));
    }

    @Test void aLostClaimOrAlarmReleasesBothKindsAndAnotherBirdCanUseTheSpot() {
        start();
        assertFalse(cells.free(SHELF,ForageTrips.FORAGE,OTHER,1,21));
        assertFalse(cells.free(SHELF,BirdLife.SHALLOW,OTHER,1,21));
        cells.release(SHELF,ForageTrips.FORAGE,BIRD);
        assertFalse(visit.advance(river,FROM,21));
        visit.end();
        visit.end();
        assertTrue(cells.free(SHELF,BirdLife.SHALLOW,OTHER,1,22));
        var second=new HeronRun();
        assertEquals(SHELF,second.find(river,FROM,cells,OTHER,22).stand());
    }

    @Test void noDoubleBookingEvenWhenATripClaimsTheCellBetweenChoiceAndDeparture() {
        leaps(LEAP,3);
        var selected=find(20);
        assertTrue(cells.claim(SHELF,ForageTrips.FORAGE,OTHER,1,20));
        assertFalse(visit.begin(selected,cells,BIRD,20));
        assertTrue(cells.free(SHELF,BirdLife.SHALLOW,OTHER,1,21));
        assertFalse(visit.active());
        assertNotEquals(SHELF,find(120).stand());
    }

    @Test void noTripDuringFeedingNestingDangerOrDarkness() {
        for(var work:Heron.Work.values()) {
            boolean free=work==Heron.Work.STAND||work==Heron.Work.WADE;
            assertEquals(free,available(work,0,false,true,.19F));
            assertFalse(available(work,0,false,true,.2F));
            assertFalse(available(work,1,false,true,0));
            assertFalse(available(work,0,true,true,0));
            assertFalse(available(work,0,false,false,0));
        }
    }

    @Test void preservingVerticalMovementAndSlowingDownForTheLastStep() {
        var motion=new Vec3(0,-.06,0);
        Vec3 travel=wade(FROM,TO,motion),finish=wade(TO.add(-.4,0,0),TO,motion);
        assertEquals(motion.y,travel.y);
        assertEquals(motion.y,finish.y);
        assertTrue(finish.x>0&&finish.x<travel.x);
    }
}
