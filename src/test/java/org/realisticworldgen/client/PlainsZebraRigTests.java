package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlainsZebraRigTests {
    private static float bottom(ModelPart... parts) {return extent(false,parts);}
    private static float extent(boolean forward,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] down={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            if(!path.isEmpty())return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                down[0]=Math.max(down[0],forward?-p.z:p.y);
            }
        });
        return down[0];
    }
    @Test void hoovesHoldTheGroundAcrossBothGaits() {
        var model=new PlainsZebraRenderer.Model(PlainsZebraRenderer.Model.layer().bakeRoot());
        var state=new PlainsZebraRenderer.State();
        for(boolean baby:new boolean[]{false,true})for(float speed:new float[]{0,.37F,.675F,1}) {
            state.isBaby=baby;
            state.ageScale=baby?.62F:1;
            state.walkAnimationSpeed=speed;
            for(int i=0;i<=140;i++) {
                state.ageInTicks=i;
                state.walkAnimationPos=i*.14F;
                model.setupAnim(state);
                float lowest=0;
                for(var leg:model.legs)lowest=Math.max(lowest,bottom(model.body,leg));
                assertEquals(24,lowest,.025,"ground at "+i+" speed "+speed);
            }
        }
    }
    @Test void warningLiftsOneHindHoof() {
        var model=new PlainsZebraRenderer.Model(PlainsZebraRenderer.Model.layer().bakeRoot());
        var state=new PlainsZebraRenderer.State();
        state.guard=1;
        state.stamp=17;
        model.setupAnim(state);
        for(int i=0;i<4;i++)assertEquals(i==2?21.2:24,bottom(model.body,model.legs[i]),.03);
        assertTrue(model.earL.xRot<-1&&model.earR.xRot<-1);
        state.stamp=27;
        model.setupAnim(state);
        assertEquals(24,bottom(model.body,model.legs[2]),.03);
    }
    @Test void foalStaysAboveTheGrassWhenWatchingDippingChewingAndRising() {
        var model=new PlainsZebraRenderer.Model(PlainsZebraRenderer.Model.layer().bakeRoot());
        var state=new PlainsZebraRenderer.State();
        state.isBaby=true;
        state.ageScale=.62F;
        var nose=model.head.getChild("nose");
        for(int phase=0;phase<4;phase++) {
            state.phase=phase*1.57F;
            state.xRot=(phase&1)==0?-13:17;
            state.yRot=phase<2?-38:38;
            float previous=0;
            for(int i=0;i<=144;i++) {
                state.ageInTicks=i*.5F;
                state.walkAnimationPos=i*.21F;
                state.walkAnimationSpeed=phase%2==0?.82F:0;
                state.graze=Math.min(1,Math.min(i,144-i)/28F);
                model.setupAnim(state);
                float height=(24-bottom(model.body,model.neck,model.head,nose))*state.ageScale/16;
                assertTrue(height>=0,"foal sinks "+height+" at "+i);
                if(i>0)assertTrue(Math.abs(height-previous)<.068,"nose jumped at "+i);
                if(state.graze==1) {
                    assertTrue(height<.035,"foal misses grass "+height);
                    for(var leg:model.legs)assertEquals(24,bottom(model.body,leg),.002);
                }
                previous=height;
            }
        }
    }
    @Test void muzzleReachesGrassWithoutSinking() {
        var model=new PlainsZebraRenderer.Model(PlainsZebraRenderer.Model.layer().bakeRoot());
        var state=new PlainsZebraRenderer.State();
        var nose=model.head.getChild("nose");
        for(int i=0;i<=90;i++) {
            state.graze=Math.min(1,i/14F);
            state.ageInTicks=i;
            model.setupAnim(state);
            float y=bottom(model.body,model.neck,model.head,nose);
            assertTrue(y<=24.02,"muzzle sinks "+y);
            if(i>=14)assertTrue(y>=23.25,"muzzle short "+y);
        }
    }
}
