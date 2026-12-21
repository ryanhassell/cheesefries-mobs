package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.Year;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.OtterRhythm.*;

class RiverOtterRhythmTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void localWinterOpensTheHoltAtNoonAndClosesItAtNight() {
        long winter=Year.TICKS*7/8;
        for(boolean south:new boolean[]{false,true}) {
            float phase=Seasons.localSeason(winter,south);
            assertEquals(south?REST:ACTIVE,local(6000,phase));
            assertEquals(south?NIGHT:REST,local(18000,phase));
            assertEquals(south?ACTIVE:REST,local(6000,Seasons.localSeason(winter+Year.TICKS/2,south)));
            for(long tick=0;tick<Year.TICKS_A_DAY;tick++) {
                var activity=local(tick,phase);
                boolean out=OtterHoltBlockEntity.outHours(activity);
                assertEquals(activity!=REST,out);
                assertEquals(out,RideCurrentGoal.willing(.9F,activity,false,false,true,4000));
                assertFalse(RideCurrentGoal.willing(.9F,activity,false,true,true,4000));
            }
        }
    }

    @Test void middayRetainsTheOldClosingTickAndDawnAndDuskStayActive() {
        assertEquals(ACTIVE,at(.1299F,false));
        assertEquals(REST,at(.13F,false));
        assertEquals(REST,at(.36F,false));
        assertEquals(ACTIVE,at(.3601F,false));
        for(boolean winter:new boolean[]{true,false}) {
            assertEquals(ACTIVE,at(.6199F,winter));
            assertEquals(winter?REST:NIGHT,at(.62F,winter));
            assertEquals(winter?REST:NIGHT,at(.9199F,winter));
            assertEquals(ACTIVE,at(.92F,winter));
            assertEquals(ACTIVE,at(.01F,winter));
        }
    }

    @Test void halfOfIdleCruiseSlotsRemainAtNightForEveryStagger() {
        for(int id=0;id<40;id++) {
            int count=0;
            for(int t=0;t<40;t++) {
                if(NIGHT.cruise(t*3,id)) count++;
                assertTrue(ACTIVE.cruise(t,id));
            }
            assertEquals(20,count);
        }
    }

    @Test void oneCompletedOrInterruptedStayPerLoadedNightAndNoChargeForFailedApproach() {
        for(int length:new int[]{600,900,1200}) {
            var stay=new OtterNightRest.Stay();
            stay.leave();
            assertTrue(stay.due(18000));
            stay.arrive(18000,length);
            for(int t=1;t<length;t++) assertTrue(stay.tick(18000+t));
            assertFalse(stay.tick(18000+length));
            assertTrue(stay.settled(),"stop still owns the grooming pose");
            stay.leave();
            assertFalse(stay.settled());
            assertFalse(stay.due(21000));
            assertTrue(stay.due(42000));
            stay.arrive(42000,length);
            assertTrue(stay.tick(42001));
            stay.leave();
            assertFalse(stay.due(42100));
            stay.arrive(66000,length);
            assertFalse(stay.tick(90000),"skipped across a day");
        }
    }

    @Test void hungerPlayDangerPupsAndLowAirTakePriority() {
        assertTrue(OtterNightRest.willing(.9F,false,true,4000));
        assertFalse(OtterNightRest.willing(.79F,false,true,4000));
        assertFalse(OtterNightRest.willing(.9F,true,true,4000));
        assertFalse(OtterNightRest.willing(.9F,false,false,4000));
        assertFalse(OtterNightRest.willing(.9F,false,true,RiverOtter.MAX_AIR/2+79));
    }

    private static final BlockPos FEET=new BlockPos(15,65,7),WATER=FEET.below().east();
    private final Map<BlockPos,BlockState> cells=new HashMap<>();
    private int missing=Integer.MIN_VALUE;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "getMinY"->-64;
                case "getHeight"->384;
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    yield cells.getOrDefault(p,Blocks.AIR.defaultBlockState());
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    @Test void ordinaryShoreFinderReachesTheDrySquareBesideSourceOrFlowingWater() {
        for(var bed:new net.minecraft.world.level.block.Block[]{Blocks.GRAVEL,Blocks.STONE,Blocks.GRASS_BLOCK}) {
            cells.put(FEET.below(),bed.defaultBlockState());
            for(int depth:new int[]{0,2}) {
                cells.put(WATER,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,depth));
                assertEquals(FEET,OtterReach.shore(level,WATER));
                assertTrue(OtterNightRest.suitable(level,FEET));
            }
        }
    }

    @Test void anUnloadedDrainedOrBlockedBankEndsTheStay() {
        cells.put(FEET.below(),Blocks.GRAVEL.defaultBlockState());
        cells.put(WATER,Blocks.WATER.defaultBlockState());
        assertTrue(OtterNightRest.suitable(level,FEET));
        for(int chunk:new int[]{0,1}) {
            missing=chunk;
            assertFalse(OtterNightRest.suitable(level,FEET));
        }
        missing=-1;
        for(var p:new BlockPos[]{FEET,FEET.above(),WATER.above()}) {
            cells.put(p,Blocks.STONE.defaultBlockState());
            assertFalse(OtterNightRest.suitable(level,FEET));
            cells.remove(p);
        }
        for(var state:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.LAVA.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,7),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,8)}) {
            cells.put(WATER,state);
            assertFalse(OtterNightRest.suitable(level,FEET));
        }
        cells.put(WATER,Blocks.WATER.defaultBlockState());
        cells.put(FEET.below(),Blocks.OAK_PLANKS.defaultBlockState());
        assertFalse(OtterNightRest.suitable(level,FEET));
    }

    @Test void aMissingChunkAnywhereInTheNavigationPaddingPreventsTheApproach() {
        assertTrue(OtterNightRest.routeLoaded(level,WATER));
        for(int chunk:new int[]{0,1,2}) {
            missing=chunk;
            assertFalse(OtterNightRest.routeLoaded(level,WATER));
        }
    }

    @Test void sharingTheHaulOutClaimsPreventsASecondNightRestOnTheSameCell() {
        var claims=new Spots.Claims();
        var one=new UUID(0,1);
        var two=new UUID(0,2);
        assertTrue(claims.claim(FEET,LooseSpots.HAUL_OUT,one,1,0));
        for(int tick=20;tick<=1200;tick+=20) {
            assertTrue(claims.refresh(FEET,LooseSpots.HAUL_OUT,one,tick));
            assertFalse(claims.claim(FEET,LooseSpots.HAUL_OUT,two,1,tick));
        }
        claims.release(FEET,LooseSpots.HAUL_OUT,one);
        assertTrue(claims.claim(FEET,LooseSpots.HAUL_OUT,two,1,1201));
    }
}
