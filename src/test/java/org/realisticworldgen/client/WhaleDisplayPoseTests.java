package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Whale;
import org.realisticworldgen.fabric.WhaleDisplay;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Whale.Work.*;

class WhaleDisplayPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final WhaleModel model=new WhaleModel(WhaleModel.createBodyLayer().bakeRoot());
    private final WhaleRenderState s=new WhaleRenderState();
    private final PoseStack stack=new PoseStack();

    private Vector3f vent() {
        model.setupAnim(s);
        var point=new Vector3f();
        model.vent(stack,point);
        assertTrue(stack.isEmpty());
        return point;
    }

    private void age(float size) {
        s.ageScale=size;
        s.isBaby=size<1;
        s.boundingBoxHeight=size<1?1.8F:3.4F;
    }

    @Test void anInterruptedRollOrBreachKeepsTheHeadAndWingsOnTheirLastPose() {
        for(float size:new float[]{1,.5F}) for(var from:new Whale.Work[]{ROLL,BREACH}) {
            age(size);
            s.work=from;
            s.release=WhaleDisplay.Release.NONE;
            s.phase=from==ROLL?.45F:.26F;
            s.roll=s.leap=1;
            s.stroke=1.5F;
            s.effort=.6F;
            var clock=new WhaleDisplay();
            clock.tick(from,s.phase,s.roll);
            var before=vent();
            var body=model.root().getChild("body");
            float bank=body.zRot,pitch=body.xRot,pec=body.getChild("pec_left").zRot;
            var left=new Vector3f();
            model.flukeEdges(stack,left,new Vector3f());
            s.work=RISE;
            s.phase=0;
            var abrupt=vent();
            assertTrue(before.distance(abrupt)>(from==BREACH?6:1.4)*size);
            clock.tick(RISE,0,.97F);
            s.release=clock.release(RISE,0);
            assertEquals(0,before.distance(vent()),.0001);
            assertEquals(bank,body.zRot,.0001);
            assertEquals(pitch,body.xRot,.0001);
            assertEquals(pec,body.getChild("pec_left").zRot,.0001);
            var held=new Vector3f();
            model.flukeEdges(stack,held,new Vector3f());
            assertEquals(0,left.distance(held),.0001);
            var previous=before;
            for(int i=0;i<WhaleDisplay.SETTLE;i++) {
                if(i>0) clock.tick(RISE,0,0);
                s.release=clock.release(RISE,1);
                var next=vent();
                assertTrue(previous.distance(next)<1.1*size,"step "+previous.distance(next));
                previous=next;
            }
            assertEquals(0,previous.distance(abrupt),.0001);
        }
    }

    @Test void aRealCrossingProducesOneLandingAndAnEarlyCancelProducesNone() {
        for(float phase:new float[]{.04F,.26F,.6F}) {
            var clock=new WhaleDisplay();
            clock.tick(BREACH,phase,0);
            boolean out=WhaleModel.breachRise(phase)>.5F;
            int landings=0;
            for(int i=0;i<=WhaleDisplay.SETTLE;i++) {
                clock.tick(RISE,0,0);
                float bow=WhaleModel.breachRise(RISE,0,clock.release(RISE,1));
                boolean now=bow>.5F;
                if(now!=out) {
                    assertFalse(now,"replayed a takeoff");
                    assertTrue(i>=6,"crash was too early");
                    landings++;
                }
                out=now;
            }
            assertEquals(phase==.26F?1:0,landings);
        }
    }

    @Test void incomingBreathAndFeedingPosesKeepTheirOwnClocksAndStayInBounds() {
        var body=model.root().getChild("body");
        var jaw=body.getChild("head").getChild("jaw");
        var vertex=new Vector3f();
        for(float size:new float[]{1,.5F}) for(var from:new Whale.Work[]{ROLL,BREACH})
            for(var to:new Whale.Work[]{RISE,LUNGE}) for(int side:new int[]{-1,1}) {
                age(size);
                var clock=new WhaleDisplay();
                clock.tick(from,from==ROLL?.45F:.26F,1);
                var bounds=WhaleRenderer.visibleBounds(new AABB(-1.7*size,0,-1.7*size,
                        1.7*size,s.boundingBoxHeight,1.7*size),size);
                s.work=to;
                for(int tick=0;tick<=WhaleDisplay.SETTLE;tick++) {
                    s.phase=tick*.025F;
                    s.turn=side;
                    s.pitch=side*.35F;
                    s.up=to==RISE?.03F*tick:0;
                    s.lunging=to==LUNGE?Math.min(1,.14F*tick):0;
                    s.effort=1;
                    s.stroke=tick*.085F;
                    clock.tick(to,s.phase,0);
                    s.release=clock.release(to,1);
                    model.setupAnim(s);
                    assertEquals(.56*s.lunging,jaw.xRot,.001);
                    assertTrue(body.xRot>=-1.08F,"summed breach and lunge pitch "+body.xRot);
                    model.root().visit(stack,(pose,path,index,cube)->{
                        for(var face:cube.polygons) for(var v:face.vertices()) {
                            pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),vertex);
                            assertTrue(vertex.y<=1.501F,path);
                            assertTrue(bounds.contains(Math.hypot(vertex.x,vertex.z),1.501-vertex.y,0),
                                    ()->path+" escaped "+vertex);
                        }
                    });
                }
            }
    }

    @Test void sprayFollowsThePosedHeadThroughTurnsAtBothAgesAndIndependentScales() {
        var feet=new Vec3(-17.7,50,31.95);
        double miss=0;
        for(float size:new float[]{1,.5F}) for(float scale:new float[]{.75F,1,1.2F})
            for(int side:new int[]{-1,1}) for(int yaw=0;yaw<360;yaw+=15) {
                age(size);
                s.scale=scale;
                s.boundingBoxHeight*=scale;
                s.work=BLOW;
                s.phase=.01F;
                s.turn=side;
                s.up=.6F;
                s.pitch=.3F;
                s.stroke=yaw*.07F;
                var point=vent();
                double fx=-Math.sin(Math.toRadians(yaw)),fz=Math.cos(Math.toRadians(yaw));
                var delta=WhaleThrows.ventPosition(feet,fx,fz,scale,point).subtract(feet);
                assertEquals(-point.z*scale,delta.x*fx+delta.z*fz,.00001);
                assertEquals(point.x*scale,delta.x*fz-delta.z*fx,.00001);
                assertEquals((1.501-point.y)*scale,delta.y,.00001);
                miss=Math.max(miss,Math.hypot(delta.x-3.6*fx*scale*size,delta.z-3.6*fz*scale*size));
            }
        assertTrue(miss>.35);
    }

    @Test void sprayRequiresLoadedOpenWaterAtTheVentAndStartsClearOfTheCrown() {
        var reads=new AtomicInteger();
        var water=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                    case "hasChunk"->(int)args[0]>=0;
                    case "getBlockState"->{
                        var p=(BlockPos)args[0];
                        reads.incrementAndGet();
                        assertTrue(p.getX()>=0);
                        if(p.getX()==1&&p.getY()==11||p.getX()==2&&p.getY()==10)
                            yield Blocks.ICE.defaultBlockState();
                        yield (p.getY()==10?Blocks.WATER:Blocks.AIR).defaultBlockState();
                    }
                    default->throw new AssertionError(m);
                });
        double top=10+8D/9;
        WhaleThrows.Surface surface=(x,z)->{
            assertTrue(x>=0);
            return x==3?Air.DRY:top;
        };
        assertNull(WhaleThrows.exposed(water,surface,new Vec3(-.01,11,0),11));
        assertNull(WhaleThrows.exposed(water,surface,new Vec3(3,11,0),11));
        assertNull(WhaleThrows.exposed(water,surface,new Vec3(0,9,0),11));
        assertNull(WhaleThrows.exposed(water,surface,new Vec3(0,11,0),9));
        assertEquals(0,reads.get());
        assertNull(WhaleThrows.exposed(water,surface,new Vec3(1,11,0),11));
        assertNull(WhaleThrows.exposed(water,surface,new Vec3(2,11,0),11));
        var below=WhaleThrows.exposed(water,surface,new Vec3(0,10.6,0),10.4);
        assertEquals(top,below.surface());
        assertEquals(top+.15,below.from());
        var above=WhaleThrows.exposed(water,surface,new Vec3(0,11.6,0),10.4);
        assertEquals(11.6,above.from());
    }
}
