package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PelicanBayTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final BlockPos TOP=new BlockPos(8,63,8);
    private static final Vec3 FISH=Vec3.atCenterOf(TOP.below());
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private int missing=Integer.MIN_VALUE,bed=61;
    private Block material(BlockPos p) {
        assertNotEquals(missing,p.getX()>>4,"read through an unloaded shore");
        return blocks.getOrDefault(p,p.getY()>63?Blocks.AIR:p.getY()<=bed?Blocks.DIRT:Blocks.WATER);
    }
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->material((BlockPos)args[0]).defaultBlockState();
                default->{
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    @Test void ordinaryRiverCodAndSecondLayerMinnowsCanReachAllFourShelves() {
        for(var id:new String[]{"river","swamp","mangrove_swamp"})
            assertTrue(VanillaHabitats.accepts("american_white_pelican",id));
        for(Direction side:Direction.Plane.HORIZONTAL) {
            blocks.clear();
            blocks.put(TOP.relative(side,3).below(),Blocks.SAND);
            // The former bay test demanded air here in every direction.
            for(Direction dir:Direction.Plane.HORIZONTAL)
                assertSame(Blocks.WATER,material(BlockPos.containing(FISH).relative(dir).above()));
            drive(side,FISH,EntityDimensions.scalable(.3F,.2F));
            drive(side,FISH,EntityTypes.COD.getDimensions());
            drive(side,FISH.add(0,.9,0),EntityTypes.COD.getDimensions());
        }
    }

    private void drive(Direction side,Vec3 start,EntityDimensions size) {
        var bay=PelicanBay.find(sea,start);
        assertNotNull(bay);
        assertEquals(side,bay.facing());
        Vec3 fish=start,velocity=Vec3.ZERO;
        var birds=new Vec3[3];
        for(int i=-1;i<=1;i++)birds[i+1]=bay.station(bay.origin(),i,0).add(0,.31,0);
        int drive=0;
        for(int tick=0;tick<70;tick++) {
            assertTrue(bay.open(sea));
            Vec3 centre=bay.centre(drive);
            for(int i=-1;i<=1;i++) {
                Vec3 delta=bay.station(centre,i,Math.min(1,drive/43.)).subtract(birds[i+1]).multiply(1,0,1);
                assertTrue(PelicanBay.inPlace(delta.add(0,-.31,0)));
                birds[i+1]=birds[i+1].add(PoolLife.cap(delta.scale(.26),.145));
            }
            for(int i=0;i<3;i++)for(int j=0;j<i;j++)assertTrue(birds[i].distanceTo(birds[j])>.84);
            velocity=bay.guide(sea,size.makeBoundingBox(fish),velocity,drive);
            assertNotNull(velocity);
            assertTrue(velocity.length()<=.096001);
            if(!bay.lifted(fish)) {
                assertEquals(0,drive);
                assertTrue(velocity.y>0);
                assertEquals(0,velocity.horizontalDistance(),1e-6);
            } else if(++drive>=44&&fish.distanceToSqr(centre)<.83) {
                assertTrue(birds[1].distanceToSqr(fish)<3.28);
                assertTrue(fish.subtract(start).dot(bay.way())>1.9);
                assertTrue(fish.y>=63&&fish.y+size.height()<64);
                return;
            }
            fish=fish.add(velocity);
        }
        fail("did not reach scoop distance");
    }

    @Test void aFlatTwoDeepRiverWorksWithoutAPlanetOrDedicatedBaitSpecies() {
        var bay=PelicanBay.find(sea,FISH);
        assertNotNull(bay);
        drive(bay.facing(),FISH,EntityTypes.COD.getDimensions());
        bed=60;
        assertNull(PelicanBay.find(sea,FISH));
        blocks.put(TOP.north(3).below(),Blocks.SAND);
        assertNull(PelicanBay.find(sea,FISH.add(0,-1,0)));
        assertNotNull(PelicanBay.find(sea,FISH));
    }

    @Test void aBlockedWingChoosesAnotherShoreAndChangesAbortTheActiveRun() {
        blocks.put(TOP.north(3).below(),Blocks.SAND);
        var bay=PelicanBay.find(sea,FISH);
        assertEquals(Direction.NORTH,bay.facing());
        blocks.put(TOP.east(2).south().above(),Blocks.OAK_LOG);
        assertFalse(bay.open(sea));
        var other=PelicanBay.find(sea,FISH);
        assertNotNull(other);
        assertNotEquals(bay.facing(),other.facing());
        blocks.clear();
        for(var material:new Block[]{Blocks.ICE,Blocks.BUBBLE_COLUMN,Blocks.AIR,Blocks.STONE}) {
            blocks.put(TOP.north(2),material);
            assertFalse(bay.open(sea));
        }
        blocks.clear();
        blocks.put(TOP,Blocks.ICE);
        assertNull(PelicanBay.find(sea,FISH));
    }

    @Test void releaseAnEscapingFishAndNeverForceItIntoAnObstacle() {
        var bay=PelicanBay.find(sea,FISH);
        var cod=EntityTypes.COD.getDimensions();
        assertNull(bay.guide(sea,cod.makeBoundingBox(FISH.add(1.5,0,0)),Vec3.ZERO,0));
        assertNull(bay.guide(sea,cod.makeBoundingBox(FISH),new Vec3(.36,0,0),0));
        assertNull(bay.guide(sea,cod.makeBoundingBox(FISH.add(0,-1,0)),Vec3.ZERO,0));
        assertNull(bay.guide(sea,EntityDimensions.scalable(1,1).makeBoundingBox(FISH),Vec3.ZERO,0));
        blocks.put(TOP,Blocks.ICE);
        var below=FISH.add(0,.48-cod.height(),0);
        assertNull(bay.guide(sea,cod.makeBoundingBox(below),Vec3.ZERO,0));
    }

    @Test void unloadedWingsAndShelfTipsAreNeverRead() {
        for(int sign:new int[]{-1,1}) {
            missing=Integer.MIN_VALUE;
            var fish=new Vec3(13.5*sign,62.5,8.5);
            var dir=sign==1?Direction.EAST:Direction.WEST;
            blocks.clear();
            blocks.put(BlockPos.containing(fish).relative(dir,3),Blocks.GRAVEL);
            var bay=PelicanBay.find(sea,fish);
            assertEquals(dir,bay.facing());
            missing=sign==1?1:-2;
            assertFalse(bay.open(sea));
            var alternate=PelicanBay.find(sea,fish);
            if(alternate!=null)assertNotEquals(dir,alternate.facing());
            assertNull(PelicanBay.find(sea,fish.add(3*sign,0,0)));
        }
    }

    @Test void noRemoteScoopAfterAFlankDropsBackOrItsLaneCloses() {
        var bay=PelicanBay.find(sea,FISH);
        var centre=bay.centre(43);
        for(int flank:new int[]{-1,1}) {
            Vec3 station=bay.station(centre,flank,1);
            Vec3 bird=station.add(0,.31,0);
            assertTrue(PelicanBay.inPlace(station.subtract(bird)));
            assertFalse(PelicanBay.inPlace(station.subtract(bird.add(0,.45,0))));
            assertFalse(PelicanBay.inPlace(station.subtract(bird.subtract(bay.way().scale(.7)))));
            blocks.put(BlockPos.containing(station).above(),Blocks.ICE);
            assertFalse(bay.open(sea));
            blocks.clear();
        }
    }
}
