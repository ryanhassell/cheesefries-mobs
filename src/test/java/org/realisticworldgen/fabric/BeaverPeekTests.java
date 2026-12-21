package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Lodging.Stay;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BeaverPeek.Spot.*;

class BeaverPeekTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private static final BlockPos LODGE=new BlockPos(14,64,-1);

    @Test void aDaytimeTripWaitsForTheFullDiveOrHaulRest() {
        var random=RandomSource.create(88L);
        // The selector reads the clocks only. It need not unpack the resident's entity data.
        var dive=new Stay(null,399,400,false);
        var haul=new Stay(null,299,300,true);
        assertEquals(-1,BeaverLodgeBlockEntity.peekIndex(List.of(dive,haul),random));
        assertEquals(1,BeaverLodgeBlockEntity.peekIndex(List.of(dive,new Stay(null,300,300,true)),random));
        assertEquals(0,BeaverLodgeBlockEntity.peekIndex(List.of(new Stay(null,400,400,false),haul),random));
    }

    @Test void oneUniformDrawSelectsAnOriginalSlotOnlyWhenSomeoneIsReady() {
        var random=RandomSource.create(8701L);
        var control=RandomSource.create(8701L);
        for(int size=0;size<=BeaverLodgeBlockEntity.CAPACITY;size++) for(int mask=0;mask<(1<<size);mask++) {
            var stays=new ArrayList<Stay>();
            var ready=new ArrayList<Integer>();
            for(int i=0;i<size;i++) {
                boolean rested=(mask&(1<<i))!=0;
                stays.add(new Stay(null,rested?801:20,800,false));
                if(rested) ready.add(i);
            }
            var original=List.copyOf(stays);
            for(int draw=0;draw<16;draw++) {
                int expected=ready.isEmpty()?-1:ready.get(control.nextInt(ready.size()));
                assertEquals(expected,BeaverLodgeBlockEntity.peekIndex(stays,random));
            }
            assertEquals(original,stays);
            assertEquals(control.nextInt(),random.nextInt(),"skip the draw if nobody can leave");
        }
    }

    @Test void everyStockedSideWinsOverTheFirstOpenWater() {
        for(var way:Direction.Plane.HORIZONTAL) {
            var raft=LODGE.relative(way,2);
            int[] reads={0};
            var visit=BeaverPeek.choose(LODGE,null,LODGE.west(6),p->{
                assertTrue(++reads[0]<=4);
                assertEquals(2,LODGE.distManhattan(p));
                return p.equals(raft)?RAFT:WATER;
            });
            assertEquals(new BeaverPeek(raft,RAFT),visit);
        }
    }

    @Test void damLodgesOnlyUseTheUpstreamMooringThenTheDam() {
        for(var way:Direction.Plane.HORIZONTAL) {
            var shelf=LODGE.relative(way,3);
            var dam=LODGE.relative(way.getClockWise(),2);
            var visit=BeaverPeek.choose(LODGE,way,dam,p->{
                assertTrue(p.equals(shelf)||p.equals(dam));
                return p.equals(dam)?WATER:null;
            });
            assertEquals(new BeaverPeek(dam,WATER),visit);
            assertEquals(shelf,BeaverPeek.choose(LODGE,way,dam,p->RAFT).at());
        }
    }

    @Test void noRemoteSavedDamOrMadeUpMooring() {
        assertNull(BeaverPeek.choose(LODGE,null,LODGE.west(1000),p->{
            assertEquals(2,LODGE.distManhattan(p));return null;
        }));
        assertEquals(LODGE.east(2),BeaverPeek.choose(LODGE,null,null,p->p.equals(LODGE.east(2))?WATER:null).at());
    }

    @Test void cannotReachFromAnotherLevelOrDriftOffWithTheBranch() {
        var visit=new BeaverPeek(LODGE,RAFT);
        var p=Vec3.atBottomCenterOf(LODGE);
        assertTrue(visit.close(p.add(-1.49,.6,0)));
        assertFalse(visit.close(p.add(-1.5,0,0)));
        assertFalse(visit.close(p.add(0,-1.26,0)));
        assertFalse(visit.close(p.add(1,0,1.2)));
    }

    @Test void iceDrainageAndRemovingTheRaftEndTheVisit() {
        var pond=new BeaverPeek(LODGE,WATER);
        var raft=new BeaverPeek(LODGE,RAFT);
        var clear=pool(true,true,Blocks.WATER,Blocks.AIR);
        assertTrue(pond.ready(clear,LODGE.east()));
        assertFalse(raft.ready(clear,LODGE.east()));
        assertFalse(pond.ready(pool(true,true,Blocks.WATER,Blocks.ICE),LODGE));
        assertFalse(pond.ready(pool(true,true,Blocks.AIR,Blocks.AIR),LODGE));
        assertFalse(pond.ready(pool(true,true,Blocks.OAK_PLANKS,Blocks.AIR),LODGE));
    }

    @Test void neverReadAnUnloadedMooringOrAcrossAnUnloadedGap() {
        assertNull(BeaverPeek.probe(pool(true,false,null,null),LODGE));
        assertFalse(new BeaverPeek(LODGE,WATER).ready(pool(false,false,null,null),LODGE.east(3)));
    }

    @Test void cannotReachTheWaterThroughALodgeWall() {
        var visit=new BeaverPeek(LODGE,WATER);
        var eye=Vec3.atBottomCenterOf(LODGE).add(-1.18,1.12,-.67);
        assertTrue(visit.visible(corner(false),eye));
        assertFalse(visit.visible(corner(true),eye));
        assertFalse(visit.visible(pool(false,false,null,null),eye));
    }

    @Test void onlyCheckingTicksReadTheSiteAndDivingCancelsBetweenChecks() {
        var visit=new BeaverPeek(LODGE,WATER);
        var feet=Vec3.atBottomCenterOf(LODGE).add(.7,.4,0);
        var eye=feet.add(0,.6,0);
        assertTrue(visit.canNibble(corner(false),feet,eye,false,0));
        for(int tick=1;tick<=4;tick++) {
            assertTrue(visit.canNibble(null,feet,eye,false,tick));
            assertFalse(visit.canNibble(null,feet,eye,true,tick));
            assertFalse(visit.canNibble(null,feet.add(1,0,0),eye,false,tick));
        }
        assertFalse(visit.canNibble(pool(true,true,Blocks.WATER,Blocks.ICE),feet,eye,false,5));
        assertFalse(visit.canNibble(pool(false,false,null,null),feet,eye,false,10));
    }

    private static LevelReader corner(boolean blocked) {
        return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (o,m,args)->switch(m.getName()) {
                    case "hasChunksAt"->true;
                    case "getFluidState"->net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState();
                    case "getBlockState"->{
                        BlockPos p=(BlockPos)args[0];
                        if(LODGE.equals(p))yield Blocks.WATER.defaultBlockState();
                        if(blocked&&LODGE.west().equals(p))yield Blocks.OAK_LOG.defaultBlockState();
                        yield Blocks.AIR.defaultBlockState();
                    }
                    default->java.lang.reflect.InvocationHandler.invokeDefault(o,m,args);
                });
    }

    private static LevelReader pool(boolean path,boolean loaded,net.minecraft.world.level.block.Block water,
                                    net.minecraft.world.level.block.Block roof) {
        return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (o,m,args)->switch(m.getName()) {
                    case "hasChunksAt"->path;
                    case "hasChunkAt"->{assertTrue(path);yield loaded;}
                    case "getBlockState"->{
                        assertTrue(loaded);
                        assertTrue(LODGE.equals(args[0])||LODGE.above().equals(args[0]));
                        yield (LODGE.equals(args[0])?water:roof).defaultBlockState();
                    }
                    default->throw new AssertionError(m);
                });
    }
}
