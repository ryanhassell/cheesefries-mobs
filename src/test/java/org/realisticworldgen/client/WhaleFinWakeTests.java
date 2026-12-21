package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Whale;

import static org.junit.jupiter.api.Assertions.*;

class WhaleFinWakeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final double WATER=63+8D/9;
    private static final UUID ID=new UUID(7,19);
    private int reads,samples,missing=Integer.MAX_VALUE;
    private BlockState cap=Blocks.WATER.defaultBlockState(),roof=Blocks.AIR.defaultBlockState();
    private final WhaleThrows.Surface surface=(x,z)->{
        assertNotEquals(missing,x>>4);
        samples++;
        return WATER;
    };
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    yield p.getY()==63?cap:p.getY()==64?roof:Blocks.AIR.defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private int roll(float age,float scale,int yaw,double depth,int stop) {
        return roll(age,scale,yaw,depth,stop,false);
    }

    private int roll(float age,float scale,int yaw,double depth,int stop,boolean left) {
        var model=new WhaleModel(WhaleModel.createBodyLayer().bakeRoot());
        var s=new WhaleRenderState();
        var stack=new PoseStack();
        var tip=new Vector3f();
        s.leftRoll=left;
        s.ageScale=age;
        s.scale=scale;
        s.boundingBoxHeight=(age<1?1.8F:3.4F)*scale;
        s.work=Whale.Work.ROLL;
        s.effort=.6F;
        var wake=new WhaleFinWake(ID);
        int hits=0;
        Vec3 last=null;
        for(int t=0;t<Whale.ROLL_TICKS;t++) {
            s.roll=Math.min(1,.03F*(t+1));
            s.phase=Math.round(100F*t/Whale.ROLL_TICKS)/100F;
            s.stroke=t*.065F;
            var f=Vec3.directionFromRotation(0,yaw+t*.2F);
            var feet=new Vec3(-1+t*.065,WATER-depth,2);
            model.setupAnim(s);
            model.rollingTip(stack,tip);
            assertTrue(stack.isEmpty());
            var point=WhaleThrows.ventPosition(feet,f.x,f.z,scale,tip);
            if(t==50) {
                var offset=point.subtract(feet);
                assertTrue((left?1:-1)*(offset.x*f.z-offset.z*f.x)>1*age*scale);
            }
            if(t==stop)s.work=Whale.Work.RISE;
            if(!WhaleFinWake.tracking(s.work,true,0,36))break;
            var hit=wake.step(sea,surface,point,age*scale,t,s.phase);
            if(hit!=null) {
                hits++;
                assertNotNull(last);
                assertTrue(last.y>WATER&&point.y<=WATER);
                assertEquals(WATER,hit.y,.0001);
                assertEquals(last.distanceTo(point),last.distanceTo(hit)+hit.distanceTo(point),.0001);
                assertTrue(hit.subtract(feet).horizontalDistance()>2*age*scale);
            }
            last=point;
        }
        return hits;
    }

    @Test void oneMovingWristContactAtDifferentScalesAndBearings() {
        for(int yaw=0;yaw<360;yaw+=45)for(float age:new float[]{1,.5F})for(float scale:new float[]{.8F,1,1.2F})
            assertEquals(1,roll(age,scale,yaw,(age<1?2.4:4)*scale,-1));
    }

    @Test void interruptedLeftRollKeepsTheSameWristUntilRelease() {
        var model=new WhaleModel(WhaleModel.createBodyLayer().bakeRoot());
        var s=new WhaleRenderState();
        s.leftRoll=true;
        s.ageScale=s.scale=s.roll=1;
        s.boundingBoxHeight=3.4F;
        s.work=Whale.Work.ROLL;
        s.phase=WhaleModel.PEAK_BANK;
        var clock=new org.realisticworldgen.fabric.WhaleDisplay();
        var stack=new PoseStack();
        var peak=new Vector3f();
        var held=new Vector3f();
        clock.tick(s.work,s.phase,s.roll);
        model.setupAnim(s);
        model.rollingTip(stack,peak);
        s.work=Whale.Work.RISE;
        clock.tick(s.work,0,0);
        s.release=clock.release(s.work,0);
        model.setupAnim(s);
        model.rollingTip(stack,held);
        assertEquals(0,peak.distance(held),.0001);
        assertTrue(held.x>1);
        assertFalse(WhaleFinWake.tracking(s.work,true,0,36));
    }

    @Test void nearPaddleCrossesOnceOrLosesContactOnInterruption() {
        for(int yaw=0;yaw<360;yaw+=45) {
            assertEquals(1,roll(1,1,yaw,4,-1,true));
            assertEquals(0,roll(1,1,yaw,4,61,true));
        }
    }

    @Test void deepOrInterruptedRollLeavesNoRing() {
        assertEquals(0,roll(1,1,120,8,-1));
        assertEquals(0,roll(1,1,120,4,61));
        assertEquals(0,roll(.5F,1,0,2.4,55));
        for(var work:Whale.Work.values())assertEquals(work==Whale.Work.ROLL,WhaleFinWake.tracking(work,true,0,0));
        assertFalse(WhaleFinWake.tracking(Whale.Work.ROLL,true,1,0));
        assertFalse(WhaleFinWake.tracking(Whale.Work.ROLL,false,0,0));
        assertFalse(WhaleFinWake.tracking(Whale.Work.ROLL,true,0,56*56));
    }

    @Test void noContactOnIceFlowingWaterOrWaterloggedWood() {
        roof=Blocks.ICE.defaultBlockState();
        assertEquals(0,roll(1,1,0,4,-1));
        roof=Blocks.AIR.defaultBlockState();
        for(var bad:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.ICE.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2)}) {
            cap=bad;
            assertEquals(0,roll(1,1,0,4,-1));
        }
    }

    private Vec3 at(double height) {return new Vec3(-.1,WATER+height,5.25);}
    @Test void anEarlyDipDoesNotSpendTheReturnStroke() {
        var wake=new WhaleFinWake(ID);
        assertNull(wake.step(sea,surface,at(-.2),1,1,.42F));
        assertNull(wake.step(sea,surface,at(.2),1,2,.43F));
        assertNull(wake.step(sea,surface,at(-.1),1,3,.44F));
        assertFalse(wake.done());
        assertNull(wake.step(sea,surface,at(.2),1,4,.45F));
        assertNotNull(wake.step(sea,surface,at(-.1),1,5,.46F));
    }
    private WhaleFinWake raised() {
        var wake=new WhaleFinWake(ID);
        assertNull(wake.step(sea,surface,at(-.2),1,9,.49F));
        assertNull(wake.step(sea,surface,at(.2),1,10,.5F));
        return wake;
    }

    @Test void absentChunkStopsBeforeSurfaceLookupAndCannotResume() {
        var wake=raised();
        missing=-1;
        reads=samples=0;
        assertNull(wake.step(sea,surface,at(-.1),1,11,.51F));
        assertEquals(0,reads+samples);
        missing=Integer.MAX_VALUE;
        assertNull(wake.step(sea,surface,at(-.2),1,12,.52F));
    }

    @Test void noReplayOnLateSightingsCameraJumpsOrTimelineChanges() {
        var late=new WhaleFinWake(ID);
        assertNull(late.step(sea,surface,at(.2),1,10,.5F));
        assertNull(late.step(sea,surface,at(-.2),1,11,.51F));
        assertNull(raised().step(sea,surface,at(-.1),1,21,.51F));
        assertNull(raised().step(sea,surface,at(-.1),1,11,.1F));
        assertNull(raised().step(sea,surface,at(-.1).add(5,0,0),1,11,.51F));
        assertNull(raised().step(sea,(x,z)->WATER+.3,at(-.1),1,11,.51F));
        var wake=raised();
        assertNotNull(wake.step(sea,surface,at(-.2),1,11,.51F));
        assertTrue(wake.done());
        assertNull(wake.step(sea,surface,at(.2),1,12,.52F));
        assertNull(wake.step(sea,surface,at(-.2),1,13,.53F));
    }
}
