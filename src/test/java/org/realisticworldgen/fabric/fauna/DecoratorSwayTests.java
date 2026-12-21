package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DecoratorSwayTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 feet=new Vec3(8.5,20,15.5);
    private final BlockPos site=BlockPos.containing(feet);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private final DecoratorSway sway=new DecoratorSway();
    private int missing=-1,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[1]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getZ()>>4);
                    reads++;
                    yield blocks.getOrDefault(p,(p.getY()<20?Blocks.SAND:Blocks.WATER).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private byte tick(int t,int cover) {return sway.step(sea,t,feet,cover,true);}
    private void start() {
        blocks.put(site.south(),Blocks.SEAGRASS.defaultBlockState());
        for(int i=1;i<8;i++)assertEquals(0,tick(i,DecoratorCrab.GRASS));
        assertEquals(0,reads);
        assertEquals(DecoratorSway.START,tick(8,DecoratorCrab.GRASS));
    }

    @Test void grassCamouflageHasAQuietIntervalAndLeavesThePlantAlone() {
        start();
        for(int i=9;i<=44;i++)assertEquals(0,tick(i,DecoratorCrab.GRASS));
        assertFalse(sway.active());
        int after=reads;
        for(int i=45;i<195;i++)assertEquals(0,tick(i,DecoratorCrab.GRASS));
        assertEquals(after,reads);
        assertEquals(DecoratorSway.START,tick(195,DecoratorCrab.GRASS));
        assertTrue(blocks.get(site.south()).is(Blocks.SEAGRASS));
    }

    @Test void bareAndMovingCrabsNeverReadTheShelf() {
        for(int i=1;i<=200;i++) {
            int cover=i<100?DecoratorCrab.BARE:DecoratorCrab.GRASS;
            assertEquals(0,sway.step(sea,i,feet,cover,i<100||i%6!=0));
        }
        assertEquals(0,reads);
    }

    @Test void aKelpTipOrIntactStalkMatchesKelpOnly() {
        for(var part:new net.minecraft.world.level.block.Block[]{Blocks.KELP,Blocks.KELP_PLANT}) {
            var s=new DecoratorSway();
            blocks.put(site.east(),part.defaultBlockState());
            if(part==Blocks.KELP_PLANT)blocks.put(site.east().above(),Blocks.KELP.defaultBlockState());
            for(int i=1;i<55;i++)assertEquals(0,s.step(sea,i,feet,DecoratorCrab.GRASS,true));
            for(int i=55;i<62;i++)assertEquals(0,s.step(sea,i,feet,DecoratorCrab.KELP,true));
            assertEquals(DecoratorSway.START,s.step(sea,62,feet,DecoratorCrab.KELP,true));
            blocks.clear();
            assertEquals(DecoratorSway.STOP,s.step(sea,63,feet,DecoratorCrab.KELP,true));
        }
    }

    @Test void noMatchAcrossAGapOrOnABrokenPlant() {
        blocks.put(site.south(2),Blocks.SEAGRASS.defaultBlockState());
        blocks.put(site.east(),Blocks.TALL_SEAGRASS.defaultBlockState());
        blocks.put(site.west(),Blocks.SEAGRASS.defaultBlockState());
        blocks.put(site.west().below(),Blocks.AIR.defaultBlockState());
        for(int i=1;i<100;i++)assertEquals(0,tick(i,DecoratorCrab.GRASS));
        blocks.clear();
        blocks.put(site.north(),Blocks.KELP_PLANT.defaultBlockState());
        for(int i=100;i<=200;i++)assertEquals(0,tick(i,DecoratorCrab.KELP));
        assertTrue(reads>0);
    }

    @Test void removalAndLostChunksReleaseTheStandWithoutSubstitution() {
        start();
        missing=1;
        blocks.put(site.west(),Blocks.SEAGRASS.defaultBlockState());
        assertEquals(DecoratorSway.STOP,tick(9,DecoratorCrab.GRASS));
        assertFalse(sway.active());
        blocks.remove(site.west());
        for(int i=10;i<250;i++)assertEquals(0,tick(i,DecoratorCrab.GRASS));
    }

    @Test void collisionOrMissingSupportPreventsAnOverhangingPose() {
        var edge=feet.add(0,0,.25);
        blocks.put(site.west(),Blocks.SEAGRASS.defaultBlockState());
        blocks.put(site.south(),Blocks.STONE.defaultBlockState());
        for(int i=1;i<50;i++)assertEquals(0,sway.step(sea,i,edge,DecoratorCrab.GRASS,true));
        blocks.remove(site.south());
        blocks.put(site.south().below(),Blocks.AIR.defaultBlockState());
        for(int i=50;i<=100;i++)assertEquals(0,sway.step(sea,i,edge,DecoratorCrab.GRASS,true));
    }

    @Test void actionDisplacementGapAndChangedCoverInterruptOnce() {
        blocks.put(site.north(),Blocks.SEAGRASS.defaultBlockState());
        for(int k=0;k<4;k++) {
            var s=new DecoratorSway();
            for(int i=1;i<=8;i++)s.step(sea,i,feet,DecoratorCrab.GRASS,true);
            assertTrue(s.active());
            assertEquals(DecoratorSway.STOP,s.step(sea,k==2?10:9,k==1?feet.add(.1,0,0):feet,
                    k==3?DecoratorCrab.KELP:DecoratorCrab.GRASS,k!=0));
            assertEquals(0,s.step(sea,11,feet,DecoratorCrab.GRASS,true));
            assertFalse(s.active());
        }
    }
}
