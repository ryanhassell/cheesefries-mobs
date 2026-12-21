package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TurtleMeadowTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos tuft=new BlockPos(16,62,16);
    private final Vec3 lip=Vec3.atBottomCenterOf(tuft).add(0,.1,0);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int reads,missing=Integer.MAX_VALUE;
    private final LevelReader pond=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing&&(int)args[1]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    assertNotEquals(missing,p.getZ()>>4);
                    reads++;
                    yield blocks.getOrDefault(p,Blocks.WATER.defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private Vec3 facing(float yaw) {return lip.subtract(Vec3.directionFromRotation(0,yaw).scale(.68));}
    private void meadow() {
        blocks.put(tuft,Blocks.SEAGRASS.defaultBlockState());
        blocks.put(tuft.below(),Blocks.MUD.defaultBlockState());
    }

    @Test void vanillaBedAndBothGrassSizesWorkAroundTheCompass() {
        for(var grass:new BlockState[]{Blocks.SEAGRASS.defaultBlockState(),Blocks.TALL_SEAGRASS.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.LOWER)})
            for(var bed:new net.minecraft.world.level.block.Block[]{Blocks.MUD,Blocks.SAND,Blocks.CLAY,Blocks.GRAVEL,
                    Blocks.DIRT,Blocks.STONE}) {
                blocks.put(tuft,grass);
                blocks.put(tuft.below(),bed.defaultBlockState());
                var initial=Map.copyOf(blocks);
                for(int angle=0;angle<360;angle+=15) {
                    reads=0;
                    assertEquals(tuft,TurtleMeadow.contact(pond,facing(angle),angle,new Vec3(0,-.004,0)));
                    assertTrue(reads<=5);
                }
                assertEquals(initial,blocks);
            }
    }

    @Test void noBitesOnTheUpperHalfBareBedKelpOrAfterAnInterruption() {
        meadow();
        var feet=facing(-90);
        assertNull(TurtleMeadow.contact(pond,feet.add(0,.5,0),-90,Vec3.ZERO));
        assertNull(TurtleMeadow.contact(pond,feet,-90,new Vec3(.046,0,0)));
        assertEquals(0,reads);
        assertEquals(tuft,TurtleMeadow.contact(pond,feet,-90,Vec3.ZERO));
        assertNull(TurtleMeadow.contact(pond,feet,90,Vec3.ZERO));
        blocks.put(tuft.below(),Blocks.OAK_PLANKS.defaultBlockState());
        assertNull(TurtleMeadow.contact(pond,feet,-90,Vec3.ZERO));
        meadow();
        for(var state:new BlockState[]{Blocks.TALL_SEAGRASS.defaultBlockState().setValue(
                BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER),Blocks.AIR.defaultBlockState(),
                Blocks.KELP.defaultBlockState(),Blocks.WATER.defaultBlockState()}) {
            blocks.put(tuft,state);
            assertNull(TurtleMeadow.contact(pond,feet,-90,Vec3.ZERO));
        }
    }

    @Test void neverReachThroughAWaterloggedCornerOrAnUnloadedChunk() {
        meadow();
        var feet=facing(-45).add(-.12,0,-.12);
        assertEquals(tuft,TurtleMeadow.contact(pond,feet,-45,Vec3.ZERO));
        blocks.put(tuft.west(),Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true));
        assertNull(TurtleMeadow.contact(pond,feet,-45,Vec3.ZERO));
        missing=0;
        assertNull(TurtleMeadow.contact(pond,feet,-45,Vec3.ZERO));
        missing=1;
        reads=0;
        assertNull(TurtleMeadow.contact(pond,feet,-45,Vec3.ZERO));
        assertEquals(0,reads);
    }

    @Test void twoSmoothOpposingPullsNeverBorrowTheSlideClock() {
        float value=0;
        int a=0,b=0,transitions=0,last=0;
        for(int t=0;t<TurtleMeadow.DURATION;t++) {
            int phase=TurtleMeadow.phase(t);
            if(phase!=last)transitions++;
            last=phase;
            float next=TurtleMeadow.ease(value,PaintedTurtle.Work.FORAGE,phase);
            assertTrue(Math.abs(next-value)<.201);
            value=next;
            if(value==1)a++;
            if(value==-1)b++;
        }
        assertEquals(4,transitions);
        assertTrue(a>=4&&b>=4);
        assertEquals(0,value,.0001);
        for(var w:PaintedTurtle.Work.values())if(w!=PaintedTurtle.Work.FORAGE)
            for(int phase=0;phase<=100;phase++)assertEquals(0,TurtleMeadow.ease(0,w,phase),.0001);
    }
}
