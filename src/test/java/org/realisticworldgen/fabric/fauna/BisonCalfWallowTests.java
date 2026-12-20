package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.WallowGoal;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.BisonCalfWallowGoal.*;

class BisonCalfWallowTests {
    @BeforeAll static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BlockPos SPOT=new BlockPos(0,64,0);
    private static final Vec3 CENTRE=Vec3.atBottomCenterOf(SPOT);
    private static final UUID ADULT=new UUID(1,1),CALF=new UUID(1,2);
    private static final class Meadow {
        final HashMap<BlockPos,BlockState> cells=new HashMap<>();
        final HashSet<BlockPos> unloaded=new HashSet<>();
        final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                    var p=(BlockPos)args[0];
                    return switch(method.getName()) {
                        case "hasChunkAt" -> !unloaded.contains(p);
                        case "getBlockState" -> {
                            assertFalse(unloaded.contains(p),"unloaded position "+p);
                            yield cells.getOrDefault(p,(p.getY()<64?Blocks.GRASS_BLOCK:Blocks.AIR).defaultBlockState());
                        }
                        default -> throw new AssertionError("Unexpected read or write "+method);
                    };
                });
    }

    @Test void onlyACompletedRollCanBeCopied() {
        for(int tick=-1;tick<WallowGoal.TOTAL;tick++) {
            assertFalse(finished(tick,tick+1));
            assertEquals(tick==WallowGoal.TOTAL-1,finished(tick,-1));
        }
        assertEquals(Bison.Work.WALLOW,Bison.workFor(true,false,false,Doing.IDLE,0));
        assertEquals(Bison.Work.RING,Bison.workFor(false,true,false,Doing.IDLE,0));
        assertEquals(Bison.Work.GRAZE,Bison.workFor(false,false,false,Doing.GRAZE,0));
    }

    @Test void oneCalfCanTakeTheExactPatchOnlyAfterAnAdultReleasesIt() {
        var claims=new Spots.Claims();
        var other=new UUID(1,3);
        assertTrue(claims.claim(SPOT,WallowGoal.CLAIM,ADULT,1,0));
        assertTrue(claims.claim(SPOT.east(),WallowGoal.CLAIM,other,1,0));
        // Adult starts near the edge of its destination after spending 170 ticks walking.
        var feet=CENTRE.add(1.21,0,.1);
        assertEquals(SPOT,reserved(claims,ADULT,feet,170));
        assertNull(reserved(claims,ADULT,feet.add(0,1,0),170));
        assertNull(reserved(claims,CALF,feet,170));
        long now=170+WallowGoal.TOTAL;
        var turn=new Turn(ADULT,SPOT,now);
        assertFalse(turn.reserve(claims,CALF,now));
        claims.release(SPOT,WallowGoal.CLAIM,ADULT);
        assertTrue(turn.reserve(claims,CALF,now));
        for(int t=0;t<APPROACH+WallowGoal.TOTAL;t++) {
            assertTrue(turn.retain(claims,CALF,now+t));
            assertFalse(claims.free(SPOT,WallowGoal.CLAIM,other,1,now+t));
        }
        turn.release(claims,CALF);
        assertTrue(claims.free(SPOT,WallowGoal.CLAIM,ADULT,1,now+300));
    }

    @Test void interruptionAndExpiryCannotEvictAReplacementOrRestartAnOldTurn() {
        var claims=new Spots.Claims();
        var turn=new Turn(ADULT,SPOT,50);
        assertTrue(turn.reserve(claims,CALF,60));
        assertTrue(turn.retain(claims,CALF,65));
        turn.release(claims,CALF);
        assertFalse(turn.retain(claims,CALF,66));
        assertTrue(claims.claim(SPOT,WallowGoal.CLAIM,ADULT,1,66));
        turn.release(claims,CALF);
        assertTrue(claims.refresh(SPOT,WallowGoal.CLAIM,ADULT,67));
        claims.release(SPOT,WallowGoal.CLAIM,ADULT);
        assertFalse(turn.reserve(claims,CALF,50+WAIT+1));
        assertEquals(0,claims.size());
    }

    @Test void requiresWitnessDistanceThenClearanceAndContinuedHerdContact() {
        var turn=new Turn(ADULT,SPOT,500);
        var calf=CENTRE.add(5,0,0);
        assertTrue(closeEnough(calf,CENTRE));
        assertFalse(closeEnough(CENTRE.add(7.01,0,0),CENTRE));
        assertFalse(turn.clearOfAdult(CENTRE.add(2.49,0,0)));
        assertTrue(turn.clearOfAdult(CENTRE.add(2.51,0,0)));
        assertTrue(turn.together(calf,CENTRE.add(-3,0,0)));
        assertFalse(turn.together(calf,CENTRE.add(-5,0,0)),"herd split");
        assertFalse(turn.together(calf,CENTRE.add(10,0,0)),"adult left the site");
        assertFalse(turn.together(calf,CENTRE.add(3,2,0)),"adult on another level");
        assertTrue(turn.recent(500+WAIT));
        assertFalse(turn.recent(501+WAIT));
        assertFalse(turn.recent(499));
    }

    @Test void everyActiveNeedAndWorkIncludingGrazingPreemptsTheCopy() {
        for(var need:Mind.Need.values()) for(var doing:Doing.values()) {
            assertEquals(need==Mind.Need.NONE&&doing==Doing.IDLE,available(true,true,need,doing,10,0));
        }
        assertFalse(available(false,true,Mind.Need.NONE,Doing.IDLE,10,0),"adult");
        assertFalse(available(true,false,Mind.Need.NONE,Doing.IDLE,10,0),"danger");
        assertFalse(available(true,true,Mind.Need.NONE,Doing.IDLE,10,11),"recent turn");
    }

    @Test void acceptsDryGrassOrBareSoilWithoutChangingThePatch() {
        var field=new Meadow();
        for(var soil:new net.minecraft.world.level.block.Block[]{Blocks.GRASS_BLOCK,Blocks.DIRT,Blocks.COARSE_DIRT}) {
            field.cells.put(SPOT.below(),soil.defaultBlockState());
            field.cells.put(SPOT,Blocks.SHORT_GRASS.defaultBlockState());
            var before=new HashMap<>(field.cells);
            assertTrue(safe(field.level,SPOT));
            assertTrue(lane(field.level,CENTRE.add(-6,0,0),SPOT));
            assertEquals(before,field.cells);
        }
    }

    @Test void rejectsChangedFootingFlamesWaterObstructionsAndUnloadedEdges() {
        var field=new Meadow();
        for(var hazard:new net.minecraft.world.level.block.Block[]{Blocks.WATER,Blocks.LAVA,Blocks.FIRE,Blocks.SWEET_BERRY_BUSH,Blocks.STONE}) {
            field.cells.put(SPOT.east(),hazard.defaultBlockState());
            assertFalse(safe(field.level,SPOT));
        }
        field.cells.clear();
        field.cells.put(SPOT.north().below(),Blocks.AIR.defaultBlockState());
        assertFalse(safe(field.level,SPOT));
        field.cells.clear();
        field.unloaded.add(SPOT.west());
        assertFalse(safe(field.level,SPOT));
        field.unloaded.clear();
        field.unloaded.add(SPOT.west(3));
        assertFalse(lane(field.level,CENTRE.add(-5,0,0),SPOT));
        assertFalse(lane(field.level,CENTRE.add(0,1,0),SPOT));
    }

    @Test void lookingAcrossAChunkCornerDoesNotReadAnUnloadedNeighbour() {
        var field=new Meadow();
        var calf=new BlockPos(-2,64,-1);
        var adult=new BlockPos(1,64,2);
        assertTrue(sightLoaded(field.level,calf,adult));
        field.unloaded.add(new BlockPos(1,64,-1));
        assertFalse(sightLoaded(field.level,calf,adult));
    }

    @Test void theCalfsFullWidthMustClearTheRouteBetweenSteps() {
        var field=new Meadow();
        var feet=new Vec3(3.5,64,2.625);
        assertTrue(lane(field.level,feet,SPOT));
        field.cells.put(new BlockPos(1,64,2),Blocks.WATER.defaultBlockState());
        assertTrue(safe(field.level,SPOT),"hazard lies beyond the roll");
        assertFalse(lane(field.level,feet,SPOT),"the corner is under the hoof between samples");
    }
}
