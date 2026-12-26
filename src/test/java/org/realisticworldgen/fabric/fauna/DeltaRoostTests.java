package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DeltaRoostTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // Small 1. A dry bar at 84, a two-wide flock at 86 and limestone at 96.
    private static final BlockPos HOME=new BlockPos(-4731,86,-5715);
    private int height=10,faces=49,ledges=49,light,upperLight;
    private boolean loaded=true,sky;
    private BlockPos obstacle,built;
    private final LevelReader room=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "getMinY" -> -64;
                case "getMaxY" -> 319;
                case "hasChunkAt" -> true;
                case "hasChunksAt" -> {
                    assertEquals(HOME.offset(-3,-1,-3),args[0]);
                    assertEquals(HOME.offset(3,1,3),args[1]);
                    yield loaded;
                }
                case "canSeeSky" -> sky;
                case "getRawBrightness" -> ((BlockPos)args[0]).getY()>HOME.getY()?upperLight:light;
                case "getBlockState" -> {
                    var p=(BlockPos)args[0];
                    var d=p.subtract(HOME);
                    int x=d.getX(),y=d.getY(),z=d.getZ();
                    assertTrue(loaded||x==0&&z==0,"neighbor read before loaded check");
                    assertTrue(Math.abs(x)<=3&&Math.abs(z)<=3&&y>=-2&&y<=13);
                    if(p.equals(built))yield (y<0?Blocks.OAK_PLANKS:Blocks.STONE_BRICKS).defaultBlockState();
                    if(p.equals(obstacle))yield Blocks.WATER.defaultBlockState();
                    // Start the support count at the central cell.
                    int order=Math.floorMod(7*x+z,49);
                    if(y==height&&order<faces)yield Blocks.STONE.defaultBlockState();
                    if(y==-2&&order<ledges)yield Blocks.CLAY.defaultBlockState();
                    yield Blocks.AIR.defaultBlockState();
                }
                default -> throw new AssertionError(method);
            });

    private boolean fits(boolean bats) {return VanillaSiteSpawns.deltaRoost(room,HOME,bats);}

    @Test void aSingleBarHeightCanReachTheRealRoof() {
        assertFalse(VanillaSiteSpawns.roost(room,HOME));
        assertTrue(VanillaSiteSpawns.roost(room,HOME.above(9)));
        light=upperLight=7;
        assertTrue(fits(true));
        assertTrue(fits(false));
        assertFalse(VanillaSiteSpawns.deltaRoost(room,HOME.above(),true));
        height=13;
        assertTrue(fits(true));
        height=14;
        assertFalse(fits(true));
        assertFalse(fits(false));
    }

    @Test void anObstructedCeilingFaceCannotCountThroughAnObstacle() {
        faces=30;
        assertTrue(fits(true));
        obstacle=HOME.offset(3,4,0);
        assertFalse(fits(true));
        assertTrue(fits(false));
        obstacle=HOME.offset(-2,-2,1);
        ledges=12;
        assertTrue(fits(false));
        obstacle=HOME.offset(1,-2,1);
        assertFalse(fits(false));
    }

    @Test void eachSpeciesNeedsEnoughReachableDryFaces() {
        faces=30;
        ledges=12;
        assertTrue(fits(true));
        assertTrue(fits(false));
        faces=29;
        assertFalse(fits(true));
        assertTrue(fits(false));
        faces=30;
        ledges=11;
        assertTrue(fits(true));
        assertFalse(fits(false));
        ledges=0;
        assertFalse(fits(true));
    }

    @Test void builtSupportsCannotCreateADeltaSiteOrFillMissingPerches() {
        built=HOME.below(2);
        assertFalse(fits(true));
        assertFalse(fits(false));
        built=HOME.above(height);
        assertFalse(fits(true));
        assertFalse(fits(false));
        ledges=12;
        faces=30;
        built=HOME.offset(1,-2,1);
        assertFalse(fits(false));
        built=HOME.offset(1,height,1);
        assertFalse(fits(true));
        built=null;
        assertTrue(fits(true));
        assertTrue(fits(false));
    }

    @Test void noBrightSkyBlockedAscentOrUnloadedFlightCircle() {
        for(boolean bats:new boolean[]{true,false}) {
            light=8;
            assertFalse(fits(bats));
            light=0;
            upperLight=8;
            assertFalse(fits(bats));
            upperLight=0;
            sky=true;
            assertFalse(fits(bats));
            sky=false;
            loaded=false;
            assertFalse(fits(bats));
            loaded=true;
            for(var p:new BlockPos[]{HOME,HOME.below(),HOME.offset(-3,0,3),HOME.offset(1,5,1),HOME.above(10)}) {
                obstacle=p;
                assertFalse(fits(bats),p.toString());
            }
            obstacle=null;
            assertTrue(fits(bats));
        }
    }
}
