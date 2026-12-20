package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Orca.Work;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Orca.Work.*;
import static org.realisticworldgen.fabric.OrcaKelpBrush.*;

class OrcaKelpBrushTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private int reads,checks;
    private int missingX=Integer.MAX_VALUE;
    private final LevelReader bed=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->{checks++;yield (int)args[0]!=missingX;}
                case "getBlockState"->{
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missingX,pos.getX()>>4);
                    reads++;
                    yield blocks.getOrDefault(pos,Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });
    private final Vec3 feet=new Vec3(4.2,15.4,3.3),swim=new Vec3(0,0,.1);
    private final BlockPos left=new BlockPos(5,15,4),right=new BlockPos(2,15,4);

    private Work swim(OrcaKelpBrush brush,int tick,Work work,Vec3 at) {
        return brush.step(bed,tick,work,true,false,at,0,swim,1);
    }

    @Test void aSingleFrondPassesAlongTheFinAndCannotTriggerTwice() {
        for(int side:new int[]{-1,1}) {
            blocks.clear();
            blocks.put(side>0?left:right,side>0?Blocks.KELP:Blocks.KELP_PLANT);
            var brush=new OrcaKelpBrush();
            Work work=CRUISE,expected=side>0?KELP_LEFT:KELP_RIGHT;
            float amount=0;
            for(int i=0;i<24;i++) {
                int before=reads;
                work=swim(brush,i,work,feet.add(swim.scale(i)));
                assertEquals(i<15?expected:CRUISE,work,"tick "+i);
                amount=ease(amount,work);
                if(i==6) assertEquals(side,amount,.001);
                assertTrue(reads-before<=5);
            }
            assertEquals(0,amount,.001);
            int cost=checks;
            for(int i=24;i<REST;i++) assertEquals(CRUISE,swim(brush,i,work,feet));
            assertEquals(cost,checks);
            assertEquals(expected,swim(brush,REST,work,feet));
        }
    }

    @Test void followsBodyHeadingAndActualCalfReach() {
        for(int side:new int[]{-1,1}) for(float size:new float[]{.5F,1})
            for(int yaw:new int[]{0,45,90,180,-90,-135}) {
                blocks.clear();
                double angle=Math.toRadians(yaw);
                var f=new Vec3(-Math.sin(angle),0,Math.cos(angle));
                var across=new Vec3(Math.cos(angle),0,Math.sin(angle));
                var point=feet.add(f.scale(.95*size)).add(across.scale(1.35*side*size)).add(0,-.1*size,0);
                blocks.put(BlockPos.containing(point),Blocks.KELP_PLANT);
                assertEquals(side>0?KELP_LEFT:KELP_RIGHT,new OrcaKelpBrush().step(
                        bed,0,CRUISE,true,false,feet,yaw,f.scale(.11),size),"yaw "+yaw+" size "+size);
            }
        blocks.clear();
        blocks.put(left,Blocks.KELP);
        assertEquals(CRUISE,new OrcaKelpBrush().step(bed,0,CRUISE,true,false,feet,0,swim,.5F));
    }

    @Test void noReactionToDistantKelpSeagrassBlockedShoulderOrBothSides() {
        for(var p:new BlockPos[]{left.above(),left.below(),left.east(),left.south(),left.north()}) {
            blocks.clear();
            blocks.put(p,Blocks.KELP);
            assertEquals(CRUISE,swim(new OrcaKelpBrush(),0,CRUISE,feet));
        }
        blocks.clear();
        blocks.put(left,Blocks.SEAGRASS);
        assertEquals(CRUISE,swim(new OrcaKelpBrush(),0,CRUISE,feet));
        blocks.put(left,Blocks.KELP);
        blocks.put(right,Blocks.KELP_PLANT);
        assertEquals(CRUISE,swim(new OrcaKelpBrush(),0,CRUISE,feet));
        blocks.remove(right);
        var edge=new Vec3(4.05,15.4,3.3);
        for(var barrier:new Block[]{Blocks.ICE,Blocks.AIR,Blocks.STONE}) {
            blocks.put(left.west(),barrier);
            assertEquals(CRUISE,swim(new OrcaKelpBrush(),0,CRUISE,edge));
        }
    }

    @Test void aLongBedIsBoundedAndAnInterruptedBrushCannotSwapSides() {
        for(int z=4;z<=9;z++) blocks.put(new BlockPos(5,15,z),Blocks.KELP_PLANT);
        var brush=new OrcaKelpBrush();
        Work work=CRUISE;
        for(int i=0;i<=LENGTH;i++) {
            work=swim(brush,i,work,feet.add(swim.scale(i)));
            assertEquals(i<LENGTH?KELP_LEFT:CRUISE,work);
        }
        brush=new OrcaKelpBrush();
        assertEquals(KELP_LEFT,swim(brush,0,CRUISE,feet));
        blocks.clear();
        blocks.put(right,Blocks.KELP);
        assertEquals(CRUISE,swim(brush,1,KELP_LEFT,feet));
        assertEquals(CRUISE,swim(brush,2,CRUISE,feet));
    }

    @Test void priorityChangesAndUnsafeMotionCancelBeforeAnyWorldRead() {
        blocks.put(left,Blocks.KELP);
        for(var priority:new Work[]{RISE,BLOW,DIVE,LINE,HARRY,BALL,PASS}) {
            var brush=new OrcaKelpBrush();
            assertEquals(KELP_LEFT,swim(brush,0,CRUISE,feet));
            int before=checks;
            assertEquals(CRUISE,swim(brush,1,priority,feet));
            assertEquals(CRUISE,swim(brush,2,CRUISE,feet));
            assertEquals(before,checks);
            float amount=1;
            for(int i=0;i<4;i++) amount=ease(amount,priority);
            assertEquals(0,amount,.001);
        }
        for(int reason=0;reason<2;reason++) {
            var brush=new OrcaKelpBrush();
            assertEquals(KELP_LEFT,swim(brush,0,CRUISE,feet));
            int before=checks;
            assertEquals(CRUISE,brush.step(bed,1,KELP_LEFT,reason!=0,reason==1,feet,0,swim,1));
            assertEquals(before,checks);
        }
        int before=checks;
        for(var v:new Vec3[]{Vec3.ZERO,swim.reverse(),swim.scale(3),swim.add(0,.06,0),swim.add(.06,0,0)})
            assertEquals(CRUISE,new OrcaKelpBrush().step(bed,0,CRUISE,true,false,feet,0,v,1));
        assertEquals(before,checks);
    }

    @Test void stopsAtAnUnloadedBorderEvenWithTheBodyInALoadedChunk() {
        var at=feet.add(11,0,0);
        blocks.put(left.offset(11,0,0),Blocks.KELP);
        var brush=new OrcaKelpBrush();
        assertEquals(KELP_LEFT,swim(brush,0,CRUISE,at));
        int before=reads;
        missingX=1;
        assertEquals(CRUISE,swim(brush,1,KELP_LEFT,at));
        assertEquals(CRUISE,swim(new OrcaKelpBrush(),0,CRUISE,at));
        assertEquals(before,reads);
    }

    @Test void anEmptySeaChecksOnlyTwoTipBlocksPerInterval() {
        var brush=new OrcaKelpBrush();
        for(int i=0;i<CHECK*10;i++) assertEquals(CRUISE,swim(brush,i,CRUISE,feet.add(swim.scale(i))));
        assertEquals(20,reads);
    }
}
