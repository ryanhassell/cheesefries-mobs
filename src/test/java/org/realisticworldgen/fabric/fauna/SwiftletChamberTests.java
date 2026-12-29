package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.NestSites;

import static org.junit.jupiter.api.Assertions.*;

class SwiftletChamberTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BlockPos HOME=new BlockPos(-1,45,15);
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private BlockPos missing,lit;
    private int sky,light;
    private final NestSites.LevelTerrain cave=new NestSites.LevelTerrain((LevelReader)Proxy.newProxyInstance(
            LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                if(method.getName().equals("hasChunkAt")) return !args[0].equals(missing);
                var at=(BlockPos)args[args.length-1];
                assertNotEquals(missing,at,"read outside loaded area");
                return switch(method.getName()) {
                    case "getBlockState" -> blocks.getOrDefault(at,Blocks.CAVE_AIR).defaultBlockState();
                    case "canSeeSky" -> at.equals(lit)&&sky==15;
                    case "getBrightness" -> !at.equals(lit)?0:args[0]==LightLayer.SKY?sky:light;
                    default -> throw new AssertionError(method);
                };
            }));

    @Test void vacantCupBeatsBareStoneOnlyWhileDarkAndAvailable() {
        var old=HOME.east(4).below(2);
        var bare=HOME.west(2);
        blocks.put(old.east(),Blocks.CALCITE);
        blocks.put(bare.west(),Blocks.CALCITE);
        var hits=List.of(bare,old);
        var random=RandomSource.create(42);
        for(int i=0;i<16;i++)
            assertEquals(old,SwiftletCups.choose(cave,HOME,random,hits,p->true,p->p.equals(old)?Direction.EAST:null));
        assertEquals(bare,SwiftletCups.choose(cave,HOME,random,hits,p->!p.equals(old),p->null));
        assertNull(SwiftletCups.choose(cave,HOME,random,hits,p->false,p->null));
        lit=old;
        light=4;
        assertTrue(SwiftletCups.accessible(cave,HOME,old,Direction.EAST));
        light=5;
        assertEquals(bare,SwiftletCups.choose(cave,HOME,random,hits,p->true,p->p.equals(old)?Direction.EAST:null));
        light=0;
        sky=13; // Side light in an existing pit. Never glue a new cup here.
        assertNull(NestSites.wallFace(cave,old));
        assertEquals(bare,SwiftletCups.choose(cave,HOME,random,hits,p->true,p->p.equals(old)?Direction.EAST:null));
        assertEquals(old,SwiftletCups.choose(cave,HOME,random,hits,old::equals,p->Direction.EAST));
        sky=15;
        assertNull(SwiftletCups.choose(cave,HOME,random,hits,old::equals,p->Direction.EAST));
    }

    @Test void theCupOpensAwayFromItsActualSupport() {
        for(var d:Direction.Plane.HORIZONTAL) {
            blocks.clear();
            var at=HOME.relative(d,5).below(3);
            var back=at.relative(d);
            blocks.put(back,Blocks.CALCITE);
            assertEquals(d,NestSites.wallFace(cave,at));
            assertTrue(SwiftletCups.accessible(cave,HOME,at,d));
            assertFalse(SwiftletCups.accessible(cave,HOME,at,d.getOpposite()));
            blocks.put(at.relative(d.getOpposite()),Blocks.WATER);
            assertFalse(SwiftletCups.accessible(cave,HOME,at,d));
            blocks.clear();
            blocks.put(back,Blocks.OAK_PLANKS);
            assertFalse(SwiftletCups.accessible(cave,HOME,at,d));
        }
    }

    @Test void skirtOneSpurButDoNotCutThroughAClosedCorner() {
        var at=HOME.east(4).south(2);
        blocks.put(at.east(),Blocks.CALCITE);
        blocks.put(HOME.east(),Blocks.CALCITE);
        assertTrue(SwiftletCups.accessible(cave,HOME,at,Direction.EAST));
        blocks.put(HOME.south(),Blocks.CALCITE);
        assertFalse(SwiftletCups.accessible(cave,HOME,at,Direction.EAST));
        blocks.remove(HOME.east());
        assertTrue(SwiftletCups.accessible(cave,HOME,at,Direction.EAST));
    }

    @Test void dropOverALowLedgeButNeverThroughTheCeiling() {
        var at=HOME.east(4).below(2);
        blocks.put(at.east(),Blocks.CALCITE);
        blocks.put(at.west(2),Blocks.CALCITE);
        assertTrue(SwiftletCups.accessible(cave,HOME,at,Direction.EAST));
        blocks.put(at.west(2).above(),Blocks.CALCITE);
        blocks.put(at.west(2).above(2),Blocks.CALCITE);
        assertFalse(SwiftletCups.accessible(cave,HOME,at,Direction.EAST));
    }

    @Test void unloadedAndFloodedApproachesPauseAndCanReopen() {
        var at=HOME.east(6);
        blocks.put(at.east(),Blocks.CALCITE);
        for(var p:List.of(at,at.east(),at.west(),HOME.east(),HOME)) {
            missing=p;
            assertFalse(SwiftletCups.accessible(cave,HOME,at,Direction.EAST));
        }
        missing=null;
        blocks.put(HOME.east(2),Blocks.WATER);
        assertNull(SwiftletCups.choose(cave,HOME,RandomSource.create(852),List.of(at),p->true,p->null));
        blocks.remove(HOME.east(2));
        assertTrue(SwiftletCups.accessible(cave,HOME,at,Direction.EAST));
        assertFalse(SwiftletCups.accessible(cave,HOME,at.east(),Direction.WEST));
    }
}
