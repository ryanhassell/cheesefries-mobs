package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LynxKittenTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void kittenSkirtsMotherOnItsOwnSideAndSettlesBehind() {
        for(int yaw=-180;yaw<180;yaw+=15) {
            double sin=Math.sin(Math.toRadians(yaw)),cos=Math.cos(Math.toRadians(yaw));
            var rear=new Vec3(sin,0,-cos);
            var right=new Vec3(cos,0,sin);
            var mother=new Vec3(-7.3,68,10.25);
            for(int sign:new int[]{-1,1}) {
                var kitten=mother.add(rear.scale(-2)).add(right.scale(.1*sign));
                for(int i=0;i<80;i++) {
                    var next=LynxGoals.kittenStep(kitten,mother,yaw);
                    if(next==null) break;
                    kitten=kitten.lerp(next,.25);
                    assertTrue(kitten.subtract(mother).dot(right)*sign>0);
                    assertTrue(kitten.distanceTo(mother)>1.2);
                }
                assertTrue(kitten.subtract(mother).dot(rear)>=3);
                assertNull(LynxGoals.kittenStep(kitten,mother,yaw));
            }
        }
    }

    @Test void noMoveFromRearOrDistantLedge() {
        assertNull(LynxGoals.kittenStep(new Vec3(0,0,-3),Vec3.ZERO,0));
        assertNull(LynxGoals.kittenStep(new Vec3(0,0,9),Vec3.ZERO,0));
        assertNull(LynxGoals.kittenStep(new Vec3(0,2,1),Vec3.ZERO,0));
        assertEquals(new Vec3(0,0,-2.65),LynxGoals.kittenStep(new Vec3(0,0,-2),Vec3.ZERO,0));
    }

    @Test void recheckWholeKittenAtChunkEdgeBeforeEachStep() {
        boolean[] loaded={true};
        var edge=new BlockPos(16,64,-1);
        var overrides=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.Block>();
        var level=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{LevelReader.class},
                (obj,method,args)->{
                    if(method.getName().equals("hasChunksAt")) return loaded[0]||((BlockPos)args[1]).getX()<16;
                    if(!method.getName().equals("getBlockState")||!loaded[0]) throw new AssertionError(method);
                    var p=(BlockPos)args[0];
                    return overrides.getOrDefault(p,p.getY()==63?Blocks.PODZOL:Blocks.FERN).defaultBlockState();
                });
        var from=new Vec3(15.15,64,-.5);
        var to=LynxGoals.kittenStep(from,new Vec3(15,64,-2),0);
        assertTrue(to.x<16);
        assertTrue(LynxGoals.clearStep(level,from,to,.3F));
        loaded[0]=false;
        assertFalse(LynxGoals.clearStep(level,from,to,.3F));
        loaded[0]=true;
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.STONE,Blocks.WATER,Blocks.SWEET_BERRY_BUSH}) {
            overrides.put(edge,block);
            assertFalse(LynxGoals.clearStep(level,from,to,.3F));
        }
        overrides.clear();
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.AIR,Blocks.MAGMA_BLOCK,Blocks.POWDER_SNOW}) {
            overrides.put(edge.below(),block);
            assertFalse(LynxGoals.clearStep(level,from,to,.3F));
        }
    }
}
