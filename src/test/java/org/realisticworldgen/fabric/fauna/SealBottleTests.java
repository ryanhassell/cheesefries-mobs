package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.DiveRhythm;
import static org.junit.jupiter.api.Assertions.*;

class SealBottleTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private int depth=3,missing=99,reads;
    private BlockPos blocked;
    private BlockState obstacle=Blocks.ICE.defaultBlockState();
    private final double top=63+Blocks.WATER.defaultBlockState().getFluidState().getOwnHeight();
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    if(p.equals(blocked)) yield obstacle;
                    yield (p.getY()>63?Blocks.AIR:p.getY()<=63-depth?Blocks.SAND:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private boolean room(boolean pup,float scale) {
        float eyes=pup?.22F:GreySeal.EYES*scale;
        var feet=new Vec3(15.25,RiverOtter.holdTarget(top,eyes),5.25);
        return SealBottle.ready(sea,feet,Vec3.ZERO,pup,scale,eyes,true);
    }

    @Test void theShortPupFitsOneBlockCloserToTheBank() {
        for(int d=1;d<=3;d++) {
            depth=d;
            assertEquals(d>=2,room(true,1));
            for(float scale:new float[]{.9F,1,1.1F}) {
                reads=0;
                assertEquals(d==3,room(false,scale));
                assertTrue(reads<=64);
            }
        }
    }

    @Test void floeRockAirPocketFlowOrUnloadedEdgeStopsTheRest() {
        assertTrue(room(false,1));
        for(var p:new BlockPos[]{new BlockPos(15,64,5),new BlockPos(16,63,5),new BlockPos(14,61,6)}) {
            blocked=p;
            assertFalse(room(false,1));
        }
        blocked=new BlockPos(15,63,5);
        obstacle=Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,2);
        assertFalse(room(false,1));
        obstacle=Blocks.AIR.defaultBlockState();
        assertFalse(room(false,1));
        blocked=null;
        reads=0;
        missing=1;
        assertFalse(room(false,1));
        assertEquals(0,reads);
    }

    @Test void interruptedOrStillSurfacingSwimmersNeverSettle() {
        var at=new Vec3(8,RiverOtter.holdTarget(top,GreySeal.EYES),5);
        assertFalse(SealBottle.ready(sea,at,Vec3.ZERO,false,1,GreySeal.EYES,false));
        assertFalse(SealBottle.ready(sea,at,new Vec3(.06,0,.06),false,1,GreySeal.EYES,true));
        assertFalse(SealBottle.ready(sea,at,new Vec3(0,.05,0),false,1,GreySeal.EYES,true));
        assertFalse(room(false,2));
        assertFalse(SealBottle.ready(sea,at.add(0,-.05,0),Vec3.ZERO,false,1,GreySeal.EYES,true));
        assertEquals(0,reads);
    }

    @Test void aRealBreathCanSettleWithoutChangingTheVerticalCorrection() {
        for(float eyes:new float[]{.22F,.405F,.495F}) {
            var pos=new Vec3(8,top-eyes+.12,5);
            var v=new Vec3(.1,.04,.02);
            int resting=0;
            for(int tick=0;tick<DiveRhythm.BREATH_MIN;tick++) {
                pos=pos.add(v);
                double rise=RiverOtter.holdVelocity(v.y*.9,pos.y,RiverOtter.holdTarget(top,eyes));
                v=new Vec3(v.x*.9,rise,v.z*.9);
                boolean pup=eyes==.22F;
                if(SealBottle.ready(sea,pos,v,pup,pup?1:eyes/GreySeal.EYES,eyes,true)) {
                    resting++;
                    double before=v.horizontalDistanceSqr();
                    v=SealBottle.settle(v);
                    assertEquals(rise,v.y);
                    assertTrue(v.horizontalDistanceSqr()<before);
                }
            }
            assertTrue(resting>=32);
            assertEquals(RiverOtter.EYE_OUT,pos.y+eyes-top,.001);
        }
    }
}
