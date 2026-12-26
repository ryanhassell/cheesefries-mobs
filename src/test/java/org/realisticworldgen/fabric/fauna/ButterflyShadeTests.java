package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ButterflyShadeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void rimChecksOnlyLoadedNeighboursWithAirAboveAFullBank() {
        var centre=new BlockPos(15,67,-16);
        int[] reads={0};
        var edge=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
            var p=(BlockPos)args[0];
            int dx=p.getX()-15,dz=p.getZ()+16;
            assertTrue(Math.abs(dx)<=1&&Math.abs(dz)<=1&&(dx!=0||dz!=0));
            if(method.getName().equals("hasChunkAt"))return dx!=1;
            assertNotEquals(1,dx);
            assertEquals("getBlockState",method.getName());
            reads[0]++;
            if(p.getY()==67)return (dz==-1&&dx==0?Blocks.STONE:Blocks.AIR).defaultBlockState();
            assertEquals(66,p.getY());
            return (dx==-1&&dz==0?Blocks.WATER:dx==0?Blocks.AIR:Blocks.CALCITE).defaultBlockState();
        });
        // Only the two western diagonals have open air above full support.
        assertEquals(0b110101110,ButterflyCloud.bankEdges(edge,centre));
        assertEquals(9,reads[0]);
    }

    private final BlockPos at=new BlockPos(15,67,-16);
    private int roof=4;
    private boolean loaded=true;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        var p=(BlockPos)args[0];
        assertEquals(at.getX(),p.getX());
        assertEquals(at.getZ(),p.getZ());
        if(method.getName().equals("hasChunkAt"))return loaded;
        assertTrue(loaded);
        int dy=p.getY()-at.getY();
        return switch(method.getName()) {
            case "canSeeSky" -> roof<0;
            case "getBlockState" -> (dy==roof?Blocks.STONE:Blocks.AIR).defaultBlockState();
            default -> throw new AssertionError(method.getName());
        };
    });

    @Test void aTemporaryRoofAllowsOneFlushAndRecoveryAtTheNormalReturn() {
        int elapsed=0;
        var flight=new ButterflyCloud.Flight();
        flight.tick(false,0);
        for(int i=1;i<=10;i++) {
            elapsed=ButterflySites.shadeTicks(level,at,elapsed);
            assertEquals(20*i,elapsed);
            for(int t=0;t<20;t++)flight.tick(elapsed>0,0);
            assertEquals(1F,flight.height(1),1e-5);
        }
        assertEquals(-1,ButterflySites.shadeTicks(level,at,elapsed));
        roof=-1;
        elapsed=ButterflySites.shadeTicks(level,at,elapsed);
        assertEquals(0,elapsed);
        for(int t=0;t<24;t++)flight.tick(elapsed>0,0);
        assertEquals(0F,flight.height(1),1e-5);
    }

    @Test void lowCoverAndMissingChunksCannotHoldTheCloud() {
        for(roof=0;roof<=2;roof++)assertEquals(-1,ButterflySites.shadeTicks(level,at,20));
        assertEquals(40,ButterflySites.shadeTicks(level,at,20));
        loaded=false;
        assertEquals(-1,ButterflySites.shadeTicks(level,at,20));
    }
}
