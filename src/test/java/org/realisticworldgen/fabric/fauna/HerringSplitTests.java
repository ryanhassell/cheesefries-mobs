package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HerringSplitTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 eye=new Vec3(12.5,40.5,8.5);
    private final Vec3 approach=new Vec3(.12,0,0);
    private int reads;
    private boolean missing;
    private BlockPos changed;
    private net.minecraft.world.level.block.state.BlockState replacement=Blocks.STONE.defaultBlockState();
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->!missing||(int)args[0]!=1;
                case "getMinY"->-64;
                case "getHeight"->384;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertFalse(missing&&p.getX()>=16);
                    reads++;
                    yield p.equals(changed)?replacement:Blocks.WATER.defaultBlockState();
                }
                default->{
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private AABB body(Vec3 centre) {
        return new AABB(centre,centre).inflate(Herring.WIDTH/2,Herring.HEIGHT/2,Herring.WIDTH/2);
    }

    @Test void aFreeSchoolOpensOnBothSidesOfTheSwimmersPath() {
        for(int i=0;i<16;i++) {
            var front=Vec3.directionFromRotation(0,i*22.5F);
            var right=new Vec3(-front.z,0,front.x);
            for(int side:new int[]{-1,1}) {
                var toFish=front.scale(3).add(right.scale(side*.8));
                var motion=new Vec3(.02,side*.04,-.01);
                reads=0;
                var kick=Herring.split(level,body(eye.add(toFish)),eye,front.scale(.12),motion,.1F);
                assertNotNull(kick);
                assertTrue(kick.dot(toFish)>0);
                assertEquals(.16,kick.dot(right)*side,1e-5);
                assertEquals(.08,kick.dot(front),1e-5);
                assertEquals(motion.y,kick.y);
                assertTrue(reads>0&&reads<=36);
                float turn=Math.abs(net.minecraft.util.Mth.wrapDegrees(
                        PelagicFish.bearing(kick)-PelagicFish.bearing(front)));
                assertEquals(1,Herring.flashOf(0,turn/3)); // even spread over three client ticks
            }
        }
    }

    @Test void onCentreFishBreakByIndividualAndOthersStayUnmoved() {
        var fish=body(eye.add(2,0,0));
        assertTrue(Herring.split(level,fish,eye,approach,Vec3.ZERO,.2F).z<0);
        assertTrue(Herring.split(level,fish,eye,approach,Vec3.ZERO,.8F).z>0);
        reads=0;
        for(var swim:new Vec3[]{Vec3.ZERO,new Vec3(.06,0,0),approach.reverse(),new Vec3(.1,.2,0)})
            assertNull(Herring.split(level,fish,eye,swim,Vec3.ZERO,.1F));
        for(var offset:new Vec3[]{new Vec3(4.1,0,0),new Vec3(2,1.3,0),new Vec3(2,0,-1.5)})
            assertNull(Herring.split(level,body(eye.add(offset)),eye,approach,Vec3.ZERO,.1F));
        assertNull(Herring.split(level,fish,eye,approach,new Vec3(0,.1,0),.1F));
        assertNull(Herring.split(level,fish,eye,approach,new Vec3(.2,0,0),.1F));
        assertEquals(0,reads);
    }

    @Test void rocksBetweenTheDiverAndFishOrAcrossTheExitAndMissingWaterStopTheKick() {
        var fish=body(eye.add(3,0,.7));
        assertNotNull(Herring.split(level,fish,eye,approach,Vec3.ZERO,.1F));
        changed=new BlockPos(14,40,8);
        assertNull(Herring.split(level,fish,eye,approach,Vec3.ZERO,.1F));
        changed=new BlockPos(16,40,10);
        assertNull(Herring.split(level,fish,eye,approach,Vec3.ZERO,.1F));
        replacement=Blocks.AIR.defaultBlockState();
        assertNull(Herring.split(level,fish,eye,approach,Vec3.ZERO,.1F));
        replacement=Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,6);
        assertNull(Herring.split(level,fish,eye,approach,Vec3.ZERO,.1F));
        changed=null;
        missing=true;
        reads=0;
        assertNull(Herring.split(level,fish,eye,approach,Vec3.ZERO,.1F));
        assertEquals(0,reads);
    }
}
