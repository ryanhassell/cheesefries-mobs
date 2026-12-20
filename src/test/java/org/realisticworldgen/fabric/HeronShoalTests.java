package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.ForageTrips;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.HeronShoal.*;

/** No leap recorder and no planet. Only current, eligible sightings returned by the local query. */
class HeronShoalTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private static final UUID BIRD=new UUID(2,1),OTHER=new UUID(2,2);
    private static final Vec3 HERE=new Vec3(4.5,10,4.5),FISH=HERE.add(7,.2,0);
    private static final BlockPos LEAP=BlockPos.containing(FISH),SHELF=LEAP.west();
    private static final Fish MOVING=new Fish(1,FISH,.04*.04),PAUSED=new Fish(2,FISH.add(0,0,1),0);
    private final HeronRun visit=new HeronRun();
    private final Spots.Claims claims=new Spots.Claims();
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private int missing=Integer.MAX_VALUE,surveys,reads;
    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "getMinY"->-64;
                case "getHeight"->384;
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"forced a block read outside the loaded channel");
                    reads++;
                    yield blocks.getOrDefault(p,p.getY()<10?Blocks.GRAVEL:p.getY()==10?Blocks.WATER:Blocks.AIR)
                            .defaultBlockState();
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    // An attempt to use the planet hotspot map would read the level's identity.
                    throw new AssertionError(m);
                }
            });

    private List<Fish> fish=List.of(MOVING,PAUSED);
    private final Survey observe=box->{
        surveys++;
        return fish.stream().filter(s->box.contains(s.feet())).toList();
    };
    private HeronRun.Site find(long tick) {return visit.find(river,HERE,claims,BIRD,tick,observe);}
    private void start() {
        var site=find(0);
        assertNotNull(site);
        assertEquals(LEAP,site.leap());
        assertEquals(SHELF,site.stand());
        assertTrue(visit.begin(site,claims,BIRD,0));
    }

    @Test void openRiverWithoutAnyRecordedLeapLeadsToAWatchOnTheShelf() {
        blocks.put(LEAP.below(),Blocks.WATER);
        start();
        Vec3 here=HERE,v=Vec3.ZERO;
        for(int tick=0;tick<=110;tick++) {
            assertTrue(visit.advance(river,here,tick));
            if(visit.watching()) break;
            v=HeronRun.wade(here,Vec3.atBottomCenterOf(SHELF),v);
            here=here.add(v);
        }
        assertTrue(visit.watching());
        assertEquals(SHELF,BlockPos.containing(here));
        assertTrue(here.distanceTo(FISH)<Heron.STRIKE_REACH);
        assertTrue(surveys<=7,"initial scan, once a second and on arrival");
    }

    @Test void emptyWaterOneSalmonOrTheSameSalmonTwiceNeverWorks() {
        fish=List.of();
        assertNull(find(0));
        fish=List.of(MOVING);
        assertNull(find(100));
        assertEquals(0,reads);
        fish=List.of(MOVING,new Fish(1,FISH.add(1,0,0),.02));
        assertNull(find(200));
    }

    @Test void oneFishMustActuallySwimAndItsNeighbourMustBeNear() {
        fish=List.of(PAUSED,new Fish(3,FISH,.024*.024));
        assertNull(find(0));
        fish=List.of(MOVING,new Fish(3,FISH.add(0,0,3.1),0));
        assertNull(find(100));
        fish=List.of(new Fish(1,FISH,SWIMMING*SWIMMING),new Fish(3,FISH.add(0,0,3),0));
        assertNotNull(find(200));
    }

    @Test void noApproachForFishBeyondTwelveBlocksOrAlreadyWithinReach() {
        for(double x:new double[]{2,12.01}) {
            var p=HERE.add(x,.2,0);
            fish=List.of(new Fish(1,p,.01),new Fish(2,p.add(0,0,.6),.01));
            assertNull(find(x<3?0:100));
        }
    }

    @Test void deepIceCoveredAndDryFishAreInvisibleToTheTrigger() {
        blocks.put(LEAP.below(),Blocks.WATER);
        fish=List.of(new Fish(1,FISH.add(0,-1,0),.01),PAUSED);
        assertNull(find(0));
        fish=List.of(MOVING,PAUSED);
        blocks.put(LEAP.above(),Blocks.ICE);
        assertNull(find(100));
        blocks.put(LEAP.above(),Blocks.AIR);
        blocks.put(LEAP,Blocks.AIR);
        assertNull(find(200));
    }

    @Test void bothFishNeedAVisiblePathThroughWaterAndAir() {
        blocks.put(LEAP.west(3),Blocks.STONE);
        blocks.put(LEAP.west(3).above(),Blocks.STONE);
        assertNull(HeronShoal.find(river,HERE,observe));
        blocks.clear();
        blocks.put(BlockPos.containing(PAUSED.feet()).above(),Blocks.STONE);
        assertNull(HeronShoal.find(river,HERE,observe));
        blocks.clear();
        assertEquals(LEAP,HeronShoal.find(river,HERE,observe));
    }

    @Test void anUnloadedFishOrGapInTheSightLineIsNeverRead() {
        missing=1;
        var bank=new Vec3(11.5,10,4.5);
        var far=bank.add(7,.2,0);
        fish=List.of(new Fish(1,far,.01),new Fish(2,far.add(1,0,0),.01));
        assertNull(HeronShoal.find(river,bank,observe));
        assertEquals(0,reads);
        missing=0;
        assertNull(HeronShoal.find(river,bank,observe));
    }

    @Test void oneFishCanPauseButTheLastDepartureEndsTheApproach() {
        start();
        assertTrue(visit.advance(river,HERE,0));
        fish=List.of(PAUSED);
        assertTrue(visit.advance(river,HERE,20));
        fish=List.of();
        assertFalse(visit.advance(river,HERE,40));
        visit.end();
        assertTrue(claims.free(SHELF,BirdLife.SHALLOW,OTHER,1,40));
        assertTrue(claims.free(SHELF,ForageTrips.FORAGE,OTHER,1,40));
        assertFalse(visit.due(HeronRun.REST-1));
        assertTrue(visit.due(HeronRun.REST));
    }

    @Test void noWaitingAtAnEmptyShelfBetweenTwoRoutineChecks() {
        start();
        assertTrue(visit.advance(river,HERE,0));
        fish=List.of();
        assertFalse(visit.advance(river,Vec3.atBottomCenterOf(SHELF),1));
        assertFalse(visit.watching());
    }

    @Test void theBirdNeverFollowsAShoalOutOfReachOfItsClaim() {
        start();
        assertTrue(visit.advance(river,HERE,0));
        fish=List.of(new Fish(2,FISH.add(2.6,0,0),.01));
        assertFalse(visit.advance(river,HERE,20));
    }

    @Test void aBlockedOrUnloadedPoolIsAbandonedEvenDuringTheWatch() {
        start();
        var stand=Vec3.atBottomCenterOf(SHELF);
        assertTrue(visit.advance(river,stand,0));
        assertTrue(visit.watching());
        missing=0;
        assertFalse(visit.advance(river,stand,20));
        visit.end();
    }

    @Test void failedScansAreSpacedOutAndDoNotPollEveryTick() {
        fish=List.of();
        assertNull(find(0));
        fish=List.of(MOVING,PAUSED);
        for(int t=1;t<HeronRun.SCAN;t++) assertNull(find(t));
        assertEquals(1,surveys);
        assertNotNull(find(HeronRun.SCAN));
        assertEquals(2,surveys);
    }
}
