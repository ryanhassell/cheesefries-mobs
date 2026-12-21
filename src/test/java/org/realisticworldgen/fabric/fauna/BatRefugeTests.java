package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BatRefugeTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlyThirdDistinctAlarmPerColonyAndDay() {
        var a=new BatRefuge();
        var b=new BatRefuge();
        for(long start:new long[]{-24000,0,24000}) {
            assertFalse(a.third(start+1000));
            assertFalse(a.third(start+1800));
            assertFalse(b.third(start+2000));
            assertTrue(a.third(start+2600));
            assertFalse(a.third(start+3400));
            assertFalse(b.third(start+3400));
        }
    }

    @Test void wheelCrossesSmoothlyAndReturnsBeforeTheEveningRoute() {
        double last=0;
        for(int t=0;t<=60;t++) {
            double out=BatRefuge.progress(t,6000+t);
            assertEquals(out,BatRefuge.progress(5000,12000-t),1e-9);
            assertTrue(out>=last&&(out-last)*8<=.2);
            last=out;
        }
        assertEquals(1,last);
        assertEquals(1,BatRefuge.progress(3000,9000));
        assertEquals(0,BatRefuge.progress(3000,12000));
    }

    private static final BlockPos HOME=new BlockPos(8,65,8);
    private boolean loaded=true,bright,blocked;
    private int height=7,faces=49;
    private final LevelReader room=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "getMinY" -> -64;
                case "getMaxY" -> 319;
                case "hasChunksAt" -> loaded;
                case "getRawBrightness" -> bright?1:0;
                case "getBlockState" -> {
                    assertTrue(loaded,"read across missing chunk");
                    var p=(BlockPos)args[0];
                    if(blocked&&p.equals(HOME.east(4).above()))yield Blocks.WATER.defaultBlockState();
                    var offset=p.subtract(HOME.east(8));
                    int index=(offset.getX()+3)*7+offset.getZ()+3;
                    yield (offset.getY()==height&&index<faces?Blocks.STONE:Blocks.AIR).defaultBlockState();
                }
                default -> throw new AssertionError(method);
            });

    private boolean fits(int bats) {
        return BatRefuge.suitable(room,HOME,Direction.EAST,bats);
    }

    @Test void hasSpaceForTheWholeColonyOrNone() {
        faces=29;
        assertTrue(fits(116));
        assertFalse(fits(117));
        faces=30;
        assertTrue(fits(120));
        height=4;
        assertFalse(fits(40));
        height=16;
        assertFalse(fits(40));
    }

    @Test void needsDarkPerchesAndAnOpenLoadedFlightCircle() {
        assertTrue(fits(56));
        bright=true;
        assertFalse(fits(56));
        bright=false;
        blocked=true;
        assertFalse(fits(56));
        blocked=false;
        loaded=false;
        assertFalse(fits(56));
    }
}
