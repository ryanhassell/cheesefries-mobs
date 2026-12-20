package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OctopusPounceTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 start=new Vec3(14.6,22.02,3.5),crab=new Vec3(15.6,22,3.5);
    private final Map<BlockPos,BlockState> edits=new HashMap<>();
    private boolean eastLoaded=true;
    private int reads;
    private final LevelReader reef=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->eastLoaded||((BlockPos)args[0]).getX()<16;
                case "hasChunksAt"->eastLoaded||((BlockPos)args[1]).getX()<16;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(eastLoaded||p.getX()<16,"unloaded block read");
                    reads++;
                    yield edits.getOrDefault(p,(p.getY()<22?Blocks.STONE:Blocks.WATER).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private OctopusPounce.Step step(OctopusPounce p,int age,Vec3 at,Vec3 prey) {
        return p.step(reef,age,at,prey,.8F,.5F);
    }

    @Test void gathersDartsAndSettlesOnceOnTheTenTickClock() {
        assertTrue(Octopus.isNight(13000));
        assertFalse(Octopus.isNight(23000));
        for(int i=0;i<8;i++) {
            var prey=start.add(Vec3.directionFromRotation(0,45*i).scale(.99)).add(0,-.02,0);
            var p=OctopusPounce.aim(reef,start,prey);
            assertNotNull(p);
            var at=start;
            assertNull(step(p,10,at,prey),"skipped straight to meal");
            for(int age=0;age<=10;age++) {
                int before=reads;
                var move=step(p,age,at,prey);
                assertNotNull(move);
                assertTrue(move.motion().length()<=.17);
                assertTrue(reads-before<=12);
                at=at.add(move.motion());
                if(age<=1)assertEquals(0,at.subtract(start).horizontalDistance(),.001);
                if(age==4)assertEquals(22.23,at.y,.001);
                if(age==5)assertEquals(.66,at.subtract(prey).horizontalDistance(),.001);
                assertEquals(age==10,move.caught());
            }
            assertEquals(22.02,at.y,.001);
            assertNull(step(p,10,at,prey),"second meal");
        }
    }

    @Test void shelfAboveSwimmingCrabAndMissingBedNeverStart() {
        var onBed=crab.add(-.01,0,0);
        assertNotNull(OctopusPounce.aim(reef,start,onBed));
        assertNull(OctopusPounce.aim(reef,start,crab),"outside the 3D gate");
        assertNull(OctopusPounce.aim(reef,start,onBed.add(-.3,.24,0)));
        edits.put(BlockPos.containing(onBed),Blocks.STONE.defaultBlockState());
        assertNull(OctopusPounce.aim(reef,start,onBed.add(-.3,1,0)));
        edits.clear();
        edits.put(BlockPos.containing(onBed).below(),Blocks.WATER.defaultBlockState());
        assertNull(OctopusPounce.aim(reef,start,onBed));
    }

    @Test void submergedSlabsSupportTheArcButSolidOverhangsDoNot() {
        var slab=Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true);
        for(int x=14;x<=15;x++)edits.put(new BlockPos(x,22,3),slab);
        var at=start.add(0,.5,0);
        var prey=crab.add(-.05,.5,0);
        var p=OctopusPounce.aim(reef,at,prey);
        assertNotNull(p);
        for(int age=0;age<3;age++)at=at.add(step(p,age,at,prey).motion());
        edits.put(new BlockPos(14,23,3),Blocks.STONE.defaultBlockState());
        assertNull(step(p,3,at,prey));
    }

    @Test void aBrokenBedAirPocketOrEscapeAtTheFinalTickPreventsCapture() {
        var prey=crab.add(-.05,0,0);
        for(int reason=0;reason<5;reason++) {
            edits.clear();
            var p=OctopusPounce.aim(reef,start,prey);
            var at=start;
            for(int age=0;age<10;age++)at=at.add(step(p,age,at,prey).motion());
            var moved=prey;
            switch(reason) {
                case 0->edits.put(BlockPos.containing(prey).below(),Blocks.WATER.defaultBlockState());
                case 1->edits.put(BlockPos.containing(prey),Blocks.AIR.defaultBlockState());
                case 2->moved=prey.add(0,.25,0);
                case 3->moved=prey.add(.33,0,0);
                case 4->moved=prey.add(0,0,.42);
            }
            assertNull(step(p,10,at,moved),"reason "+reason);
        }
    }

    @Test void aLostClaimCannotBeStolenBackOnTheLastTick() {
        var target=UUID.randomUUID();
        var owner=UUID.randomUUID();
        var other=UUID.randomUUID();
        // The reservation table only uses its level as a key. Keep this
        // isolated with unique IDs and release both potential owners.
        try {
            assertTrue(OctopusSpots.claim(null,target,owner,100,OctopusSpots.PREY_TICKS));
            assertTrue(OctopusPounce.keep(null,target,owner,200,100));
            assertEquals(owner,OctopusSpots.holder(null,target,301));
            assertFalse(OctopusPounce.keep(null,target,owner,400,300),"expired claim");
            assertTrue(OctopusSpots.claim(null,target,other,400,OctopusSpots.PREY_TICKS));
            assertFalse(OctopusPounce.keep(null,target,owner,401,400));
            OctopusSpots.release(null,target,owner);
            assertEquals(other,OctopusSpots.holder(null,target,401));
        } finally {
            OctopusSpots.release(null,target,owner);
            OctopusSpots.release(null,target,other);
        }
    }

    @Test void aDiagonalRockBlocksTheStrikeEvenWhenBothEndsAreInWater() {
        var at=new Vec3(14.55,22.02,3.55);
        var prey=new Vec3(15.22,22,4.22);
        var clear=OctopusPounce.aim(reef,at,prey);
        assertNotNull(step(clear,0,at,prey));
        edits.put(new BlockPos(15,22,3),Blocks.STONE.defaultBlockState());
        var blocked=OctopusPounce.aim(reef,at,prey);
        assertNotNull(blocked);
        assertNull(step(blocked,0,at,prey));
    }

    @Test void onlyTheEdgeOfTheWebCrossesTheUnloadedBoundary() {
        var at=start.add(.4,0,0);
        var prey=crab.add(.35,0,0);
        var p=OctopusPounce.aim(reef,at,prey);
        eastLoaded=false;
        assertNotNull(OctopusPounce.aim(reef,at,prey),"both feet still loaded");
        assertNull(step(p,0,at,prey));
    }

    @Test void unloadedNeighborStopsTheWebWithoutReadingIt() {
        var near=start.add(.5,0,0);
        var prey=crab.add(.48,0,0);
        var p=OctopusPounce.aim(reef,near,prey);
        assertNotNull(p);
        var first=step(p,0,near,prey);
        assertNotNull(first);
        eastLoaded=false;
        assertNull(step(p,1,near.add(first.motion()),prey));
        assertNull(OctopusPounce.aim(reef,near,prey));
        int before=reads;
        assertNull(OctopusPounce.aim(reef,near,prey.add(12,0,0)));
        assertEquals(before,reads);
    }
}
