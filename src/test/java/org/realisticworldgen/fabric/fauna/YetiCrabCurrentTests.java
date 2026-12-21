package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class YetiCrabCurrentTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final YetiCrabCurrent current=new YetiCrabCurrent();
    private final BlockPos centre=new BlockPos(15,8,6);
    private final Vec3 feet=Vec3.atCenterOf(centre).add(0,-YetiCrabCluster.HEIGHT/2,0);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int reads,missing=Integer.MIN_VALUE,tick;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"unloaded column");
                    reads++;
                    yield blocks.getOrDefault(p,Blocks.WATER.defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private void column(BlockPos p,boolean down) {
        var bubble=Blocks.BUBBLE_COLUMN.defaultBlockState().setValue(BubbleColumnBlock.DRAG_DOWN,down);
        for(int i=-1;i<=1;i++)blocks.put(p.above(i),bubble);
    }

    private void step(int ticks,Direction face) {
        for(int i=0;i<ticks;i++)current.tick(sea,feet,face,tick++,true);
    }

    @Test void mapsBothCurrentsToTheRightStripOnEveryWall() {
        for(var face:Direction.Plane.HORIZONTAL) {
            blocks.clear();
            var positive=switch(face) {
                case SOUTH->centre.east();
                case NORTH->centre.west();
                case EAST->centre.north();
                case WEST->centre.south();
                default->throw new AssertionError();
            };
            column(positive,false);
            column(centre.offset(centre.subtract(positive)),true);
            step(20,face);
            assertEquals(-1,current.sample(0,1));
            assertEquals(0,current.sample(1,1));
            assertEquals(1,current.sample(2,1));
            current.tick(sea,feet,face,tick,false);
            assertEquals(0,current.sample(2,0));
        }
    }

    @Test void onlyContinuousColumnsActOnTheArms() {
        column(centre,false);
        column(centre.east(),true);
        blocks.put(centre.above(),Blocks.WATER.defaultBlockState());
        blocks.put(centre.west(),Blocks.MAGMA_BLOCK.defaultBlockState());
        blocks.put(centre.east().below(),blocks.get(centre));
        step(20,Direction.SOUTH);
        for(int i=0;i<3;i++)assertEquals(0,current.sample(i,1));
    }

    @Test void waterIsCheapAndAReversalPassesThroughNeutral() {
        step(20,Direction.SOUTH);
        assertEquals(6,reads);
        column(centre,false);
        step(1,Direction.SOUTH);
        assertEquals(1F/32,current.sample(1,.5F));
        step(19,Direction.SOUTH);
        assertEquals(1,current.sample(1,1));
        column(centre,true);
        step(16,Direction.SOUTH);
        assertEquals(0,current.sample(1,1));
        step(16,Direction.SOUTH);
        assertEquals(-1,current.sample(1,1));
        assertTrue(reads<=8*9);
    }

    @Test void missingChunksFadeWithoutReadsAndLeavingWaterClearsImmediately() {
        column(centre.east(),true);
        step(20,Direction.SOUTH);
        assertEquals(-1,current.sample(2,1));
        missing=1;
        step(20,Direction.SOUTH);
        assertEquals(0,current.sample(2,1));
        missing=0;
        column(centre.east(),false);
        step(20,Direction.SOUTH);
        assertEquals(1,current.sample(2,1));
        int before=reads;
        current.tick(sea,feet,Direction.SOUTH,60,false);
        assertEquals(before,reads);
        assertEquals(0,current.sample(2,.25F));
    }
}
