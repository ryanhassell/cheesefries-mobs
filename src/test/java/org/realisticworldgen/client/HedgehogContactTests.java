package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.HedgehogShoulder;
import org.realisticworldgen.fabric.fauna.Hedgehog;

import static org.junit.jupiter.api.Assertions.*;

class HedgehogContactTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static HedgehogRenderer renderer() {
        return new HedgehogRenderer(new EntityRendererProvider.Context(null,null,null,null,null,null,null,null,null,null,null) {
            @Override public ModelPart bakeLayer(ModelLayerLocation layer) {
                assertEquals(HedgehogRenderer.LAYER,layer);
                return HedgehogModel.createBodyLayer().bakeRoot();
            }
        });
    }

    @Test void sixClosingStepsNeverTriggerTheTimedPeek() {
        var state=new HedgehogRenderState();
        float ball=0;
        for(int tick=0;tick<Hedgehog.CLOSE_TICKS;tick++) {
            ball=Hedgehog.easeBall(ball,1);
            HedgehogRenderer.fill(state,Math.round(ball*100)/100F,0,.5F);
            assertEquals(0,state.peek,1e-6,"closing at "+state.ball);
        }
        HedgehogRenderer.fill(state,Hedgehog.PEEK,0,.5F);
        assertEquals(1,state.peek);
    }

    @Test void warningLiftsTheQuillsWhileTheRimStaysPlanted() {
        var model=new HedgehogModel(HedgehogModel.createBodyLayer().bakeRoot());
        var s=new HedgehogRenderState();
        for(float ball:new float[]{Hedgehog.PEEK,.83F,1F})for(int phase=0;phase<8;phase++) {
            HedgehogRenderer.fill(s,ball,0,phase/8F);
            s.ageInTicks=phase*11;
            float start=0;
            for(int frame=0;frame<=2*Hedgehog.BRISTLE_TICKS;frame++) {
                s.bristleTime=frame*.5F;
                model.setupAnim(s);
                float[] bounds={0,100,100,100};
                var p=new Vector3f();
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p).mul(16);
                        bounds[0]=Math.max(bounds[0],p.y);
                        if(path.endsWith("/spine")) bounds[1]=Math.min(bounds[1],p.y);
                        if(path.endsWith("/snout")) bounds[2]=Math.min(bounds[2],p.z);
                        if(path.endsWith("/hood")) bounds[3]=Math.min(bounds[3],p.z);
                    }
                });
                assertEquals(24,bounds[0],.001F);
                if(ball==1) assertTrue(bounds[2]>bounds[3]+.3F,"nose stays tucked");
                if(frame==0) start=bounds[1];
                if(frame==4) assertTrue(start-bounds[1]>.42F,"visible lift");
                if(frame==2*Hedgehog.BRISTLE_TICKS) assertEquals(start,bounds[1],.001F);
            }
        }
        s.bristleTime=2;
        s.onShoulder=true;
        HedgehogRenderer.fill(s,1,0,.5F);
        assertEquals(0,s.bristleTime);
    }

    @Test void noseContinuesOutwardAsThePeekEnds() {
        var model=new HedgehogModel(HedgehogModel.createBodyLayer().bakeRoot());
        var s=new HedgehogRenderState();
        float ball=Hedgehog.PEEK,previous=0;
        for(int tick=0;tick<=7;tick++) {
            s.ageInTicks=tick;
            HedgehogRenderer.fill(s,Math.round(ball*100)/100F,0,.25F);
            model.setupAnim(s);
            float[] nose={0};
            model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                if(path.endsWith("/snout")) for(var face:cube.polygons) for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
                    nose[0]=Math.min(nose[0],p.z*16F);
                }
            });
            assertTrue(nose[0]<=previous+.05F,"nose retreated from "+previous+" to "+nose[0]);
            previous=nose[0];
            ball=Hedgehog.easeBall(ball,0);
        }
    }

    @Test void weightTransfersBetweenPawsAndQuillsWithoutHoverOrClipping() {
        var model=new HedgehogModel(HedgehogModel.createBodyLayer().bakeRoot());
        var s=new HedgehogRenderState();
        for(float speed:new float[]{0F,.8F}) for(int tick=0;tick<6;tick++) {
            s.ageInTicks=tick*6.5F;
            s.walkAnimationSpeed=speed;
            s.walkAnimationPos=tick*.55F;
            for(float ball:new float[]{.4F,.5F,.67F,.83F,1F,.9F,.8F,.7F,.6F,.33F,.17F,.1F,0F}) {
                HedgehogRenderer.fill(s,ball,Math.max(0,1-ball*1.4F),tick/6F);
                model.setupAnim(s);
                float[] bottom={0,0,0};
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    int group=path.contains("/leg")?1:path.contains("/spine")?2:0;
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
                        bottom[group]=Math.max(bottom[group],p.y*16F);
                    }
                });
                assertTrue(bottom[0]<24F,"body touches floor at "+ball);
                assertEquals(24F,Math.max(bottom[1],bottom[2]),.001F,"ball="+ball+", tick="+tick);
                if(ball==1F) assertTrue(bottom[1]<bottom[2]-0.5F,"feet outside the ball");
            }
        }
    }

    private static final class Capture extends SubmitNodeStorage {
        int models;
        float height,bottom;
        @Override public <S> void submitModel(Model<? super S> model,S state,PoseStack pose,RenderType type,int light,
                                              int overlay,int color,UvMapping uv,int outline) {
            models++;
            model.setupAnim(state);
            var low=new Vector3f(Float.POSITIVE_INFINITY);
            var high=new Vector3f(Float.NEGATIVE_INFINITY);
            model.root().getExtentsForGui(pose,p->{low.min(p);high.max(p);});
            height=high.y-low.y;
            bottom=low.y;
        }
    }

    @Test void youngAndAdultUseTheirOwnScaleThroughShoulderAndEmptyFrames() {
        var renderer=renderer();
        var s=renderer.createRenderState();
        for(boolean perched:new boolean[]{false,true,false}) {
            s.onShoulder=perched;
            s.bodyRot=65;
            var seat=HedgehogShoulder.offset(s.bodyRot,1F,false);
            float adult=0;
            for(boolean baby:new boolean[]{false,true}) {
                s.isBaby=baby;
                s.ageScale=baby?.5F:1F;
                HedgehogRenderer.fill(s,1F,0,.25F);
                var pose=new PoseStack();
                if(perched) pose.translate(seat.x,seat.y,seat.z);
                var frame=new Capture();
                renderer.submit(s,pose,frame,null);
                assertEquals(1,frame.models);
                if(!baby) adult=frame.height;
                else assertEquals(adult*.5F,frame.height,1e-5,"baby height");
                // The living renderer lifts the model 1.501 blocks and its feet are at 1.5.
                assertEquals((perched?seat.y:0)+.001*s.ageScale,frame.bottom,.0001,"support height");
                assertEquals(perched?0F:HedgehogRenderer.SHADOW*s.ageScale,renderer.getShadowRadius(s),1e-5);
                s.isInvisible=s.isInvisibleToPlayer=true;
                var empty=new Capture();
                renderer.submit(s,pose,empty,null);
                assertEquals(0,empty.models);
                s.isInvisible=s.isInvisibleToPlayer=false;
            }
        }
    }
}
