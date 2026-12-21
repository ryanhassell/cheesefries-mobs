package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SealNursingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final HashMap<BlockPos,BlockState> changes=new HashMap<>();
    private int missing=-99;
    private final LevelReader shore=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missing,pos.getX()>>4);
                    yield changes.getOrDefault(pos,(pos.getY()==62?Blocks.PACKED_ICE:Blocks.AIR).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    @Test void bothFlanksAndEveryHeadingGiveRoomForTheTwoBodies() {
        var mother=new Vec3(15.5,63,-3.5);
        for(int yaw=-180;yaw<180;yaw+=5) for(int sign:new int[]{-1,1}) {
            var normal=new Vec3(Math.cos(Math.toRadians(yaw)),0,Math.sin(Math.toRadians(yaw))).scale(sign);
            var start=mother.add(normal.scale(2.5));
            var pad=SealNursing.flank(mother,yaw,start);
            assertNotNull(pad);
            assertEquals(.88,pad.subtract(mother).dot(normal),1e-6);
            assertTrue(pad.distanceTo(mother)>(GreySeal.WIDE*GreySeal.COW_SCALE+GreySeal.PUP_WIDE)/2+.055);
            assertEquals(0,Mth.wrapDegrees(SealNursing.bearing(mother.subtract(pad))-yaw-sign*90),.001);
            assertTrue(SealNursing.clear(shore,start,pad));
        }
    }

    @Test void easeOffOnRockAndIceBeforeOvershootingTheFlank() {
        for(var floor:new net.minecraft.world.level.block.Block[]{Blocks.STONE,Blocks.PACKED_ICE,Blocks.BLUE_ICE}) {
            double f=floor.getFriction();
            for(int i=10;i<=212;i++) {
                double gap=i/100.0,v=0;
                for(int tick=0;tick<SealNursing.APPROACH;tick++) {
                    if(Math.abs(gap)<=.04&&Math.abs(v)<.01)break;
                    var offset=new Vec3(gap,0,0);
                    double rate=Math.abs(gap)<=.04?0:SealNursing.pace(offset,new Vec3(v,0,0),f);
                    if(Math.abs(v)<.003)v=0;
                    v+=Math.copySign(rate*GreySeal.SPEED*.216/(f*f*f),gap);
                    gap-=v;
                    assertTrue(gap>-.08);
                    v*=.91*f;
                }
                assertTrue(Math.abs(gap)<=.04&&Math.abs(v)<.01);
            }
        }
    }

    @Test void noCrossingTheBodyOrCallingAcrossAHeightStep() {
        var cow=new Vec3(10.5,63,3.5);
        assertNull(SealNursing.flank(cow,0,cow.add(0,0,2)));
        assertNull(SealNursing.flank(cow,0,cow.add(.6,0,-1)));
        assertNull(SealNursing.flank(cow,0,cow.add(1,1,0)));
        assertNull(SealNursing.flank(cow,0,cow.add(3.1,0,0)));
    }

    @Test void gapFloodHotStoneAndUnloadedEdgeCancelEvenAfterAValidApproach() {
        var cow=new Vec3(14.5,63,.5);
        var pup=cow.add(2.9,0,0);
        var pad=SealNursing.flank(cow,0,pup);
        var crossing=new BlockPos(16,63,0);
        assertTrue(SealNursing.clear(shore,pup,pad));
        for(var floor:new net.minecraft.world.level.block.Block[]{Blocks.AIR,Blocks.WATER,Blocks.MAGMA_BLOCK,Blocks.OAK_SLAB}) {
            changes.put(crossing.below(),floor.defaultBlockState());
            assertFalse(SealNursing.clear(shore,pup,pad));
        }
        changes.clear();
        changes.put(crossing,Blocks.OAK_FENCE.defaultBlockState());
        assertFalse(SealNursing.clear(shore,pup,pad));
        changes.clear();
        missing=1;
        assertFalse(SealNursing.clear(shore,pup,pad));
        assertTrue(SealNursing.clear(shore,cow,pad));
    }
}
