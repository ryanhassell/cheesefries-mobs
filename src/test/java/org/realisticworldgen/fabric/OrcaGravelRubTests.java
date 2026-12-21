package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Orca.Work.*;
import static org.realisticworldgen.fabric.OrcaGravelRub.*;

class OrcaGravelRubTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 HERE=new Vec3(8.5,10.08,8.5),SLOW=new Vec3(0,0,.13);
    private int missing=Integer.MAX_VALUE,reads;
    private BlockPos changed;
    private BlockState obstacle;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "getMinY"->-64;
                case "getHeight"->384;
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    reads++;
                    assertNotEquals(missing,p.getX()>>4);
                    if(p.equals(changed))yield obstacle;
                    yield (p.getY()<10?Blocks.GRAVEL:Blocks.WATER).defaultBlockState();
                }
                default->{
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    @Test void straightGlidesAtBothAgesRejoinTheSameSwimAndRest() {
        for(boolean calf:new boolean[]{false,true})for(int yaw=0;yaw<360;yaw+=45) {
            var run=new OrcaGravelRub();
            var v=Vec3.directionFromRotation(0,yaw).scale(.13);
            float pressure=0;
            for(int t=0;t<LENGTH;t++) {
                var point=HERE.add(v.scale(t));
                float phase=run.step(sea,t,t==0?CRUISE:GRAVEL_RUB,true,calf,point,yaw,v);
                assertEquals(t/(float)LENGTH,phase);
                pressure=ease(pressure,GRAVEL_RUB,phase);
                if(t>=8&&t<28)assertEquals(1,pressure);
            }
            assertTrue(pressure<.2F);
            assertEquals(-1,run.step(sea,LENGTH,GRAVEL_RUB,true,calf,HERE,yaw,v));
            int before=reads;
            assertFalse(run.due(REST-1));
            assertEquals(-1,run.step(sea,REST-1,CRUISE,true,calf,HERE,yaw,v));
            assertEquals(before,reads);
            assertEquals(0,run.step(sea,REST,CRUISE,true,calf,HERE,yaw,v));
        }
    }

    @Test void calfMayKeepItsOwnSideButNeverApproachAcrossTheMother() {
        for(int side:new int[]{-1,1})for(int yaw=0;yaw<360;yaw+=15) {
            var calf=OrcaFamilyRoll.flank(HERE,yaw,side);
            assertTrue(beside(calf,HERE,yaw,yaw,side));
            assertFalse(beside(calf,HERE,yaw,yaw,-side));
            assertFalse(beside(calf,HERE,yaw,yaw+15,side));
            assertFalse(beside(HERE.lerp(calf,.75),HERE,yaw,yaw,side));
            assertFalse(beside(calf.add(0,.7,0),HERE,yaw,yaw,side));
        }
    }

    @Test void ordinarySandSparsePebblesDeepWaterAndStaleWorkDoNotStart() {
        var run=new OrcaGravelRub();
        changed=new BlockPos(8,9,10);
        obstacle=Blocks.SAND.defaultBlockState();
        assertEquals(-1,run.step(sea,0,CRUISE,true,false,HERE,0,SLOW));
        int before=reads;
        changed=null;
        for(int i=1;i<CHECK;i++)assertEquals(-1,run.step(sea,i,CRUISE,true,false,HERE,0,SLOW));
        assertEquals(before,reads);
        for(var w:Orca.Work.values())if(w!=CRUISE)
            assertEquals(-1,new OrcaGravelRub().step(sea,0,w,true,false,HERE,0,SLOW));
        for(var v:new Vec3[]{Vec3.ZERO,SLOW.scale(3),SLOW.add(.1,0,0),SLOW.add(0,.04,0)})
            assertEquals(-1,new OrcaGravelRub().step(sea,0,CRUISE,true,false,HERE,0,v));
        assertEquals(-1,run.step(sea,CHECK,CRUISE,true,true,HERE.add(0,.16,0),0,SLOW));
        assertEquals(before,reads);
        assertEquals(-1,run.step(sea,2*CHECK,CRUISE,true,false,HERE.add(0,2,0),0,SLOW));
    }

    @Test void alarmBreathAgeChangeAndMissingTicksCancelWithoutAResume() {
        for(int reason=0;reason<4;reason++) {
            var run=new OrcaGravelRub();
            assertEquals(0,run.step(sea,0,CRUISE,true,true,HERE,0,SLOW));
            int before=reads;
            assertEquals(-1,run.step(sea,reason==3?5:1,reason==1?RISE:GRAVEL_RUB,reason!=0,reason!=2,HERE,0,SLOW));
            assertEquals(-1,run.step(sea,6,GRAVEL_RUB,true,true,HERE,0,SLOW));
            assertEquals(before,reads);
        }
    }

    @Test void aNarrowShelfCanSupportACalfButAnAdultWouldHangOverTheEdge() {
        changed=new BlockPos(9,9,8);
        obstacle=Blocks.WATER.defaultBlockState();
        assertEquals(-1,new OrcaGravelRub().step(sea,0,CRUISE,true,false,HERE,0,SLOW));
        assertEquals(0,new OrcaGravelRub().step(sea,0,CRUISE,true,true,HERE,0,SLOW));
    }

    @Test void obstaclesAcrossTheActualBodyCancelEvenOutsideTheCollisionBox() {
        for(boolean calf:new boolean[]{true,false})
            for(var block:new BlockState[]{Blocks.ICE.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                    Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true),
                    Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,3)})
                for(var where:new BlockPos[]{new BlockPos(8,10,calf?6:3),new BlockPos(calf?9:10,10,8),
                        new BlockPos(8,calf?12:13,8)}) {
                    var run=new OrcaGravelRub();
                    changed=null;
                    assertEquals(0,run.step(sea,0,CRUISE,true,calf,HERE,0,SLOW));
                    changed=where;
                    obstacle=block;
                    assertEquals(-1,run.step(sea,1,GRAVEL_RUB,true,calf,HERE,0,SLOW));
                }
    }

    @Test void aMissingFlipperChunkStopsBeforeAnyBlockRead() {
        var adult=new OrcaGravelRub();
        var seam=new Vec3(14,10,8);
        assertEquals(0,adult.step(sea,0,CRUISE,true,false,seam,0,SLOW));
        missing=1;
        reads=0;
        assertEquals(-1,adult.step(sea,1,GRAVEL_RUB,true,false,seam,0,SLOW));
        assertEquals(0,reads);
        assertEquals(0,new OrcaGravelRub().step(sea,0,CRUISE,true,true,seam,0,SLOW));
    }
}
