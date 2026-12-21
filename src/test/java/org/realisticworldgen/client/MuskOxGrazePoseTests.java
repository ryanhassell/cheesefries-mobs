package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MuskOxGrazePoseTests {
    private final PoseStack stack=new PoseStack();
    private final Vector3f point=new Vector3f();

    private float lip,skull;

    private void measure(MuskOxModel model,MuskOxRenderState state) {
        model.setupAnim(state);
        lip=skull=Float.POSITIVE_INFINITY;
        model.root().visit(stack,(pose,path,index,cube)->{
            boolean mouth=path.endsWith("/muzzle");
            if(!mouth&&!path.endsWith("/head"))return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                float height=24-16*point.y;
                if(mouth)lip=Math.min(lip,height);
                else skull=Math.min(skull,height);
            }
        });
    }

    private void graze(boolean calf) {
        var root=(calf?MuskOxModel.createCalfLayer():MuskOxModel.createBodyLayer()).bakeRoot();
        var model=new MuskOxModel(root,calf);
        var state=new MuskOxRenderState();
        state.isBaby=calf;
        float low=100,high=-100;
        // The calf has a separate mesh. Check the lowest corners through the approach,
        // a full 90-tick feed and its release, including the side tilt during chewing.
        for(int j=0;j<7;j++)for(int i=0;i<=240;i++) {
            float t=i*.5F;
            state.individual=j/7F;
            state.ageInTicks=t+j*211.3F;
            state.graze=Math.clamp(Math.min(t*.035F,1-(t-90)*.035F),0,1);
            measure(model,state);
            assertTrue(skull>=0,()->"skull below grass by "+(-skull));
            assertTrue(lip>=0,()->"lip below grass by "+(-lip));
            if(state.graze==1) {
                low=Math.min(low,lip);
                high=Math.max(high,lip);
            }
        }
        assertTrue(low<.06F,"missed grass");
        assertTrue(high-low>.5F,"lost chewing lift");
    }

    @Test void adultGrazesAtGrassHeight() {graze(false);}
    @Test void calfGrazesAtGrassHeight() {graze(true);}

    @Test void walkingAndDefenseCanInterruptWithoutBuryingTheFaceOrShiftingTheNextPose() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?MuskOxModel.createCalfLayer():MuskOxModel.createBodyLayer()).bakeRoot();
            var model=new MuskOxModel(root,calf);
            var neck=root.getChild("body").getChild("neck");
            float rest=neck.y;
            var s=new MuskOxRenderState();
            s.isBaby=calf;
            for(int action=0;action<3;action++)for(int i=0;i<=60;i++) {
                float t=i*.5F;
                s.graze=Math.max(0,1-t*.035F);
                s.ageInTicks=t+41.5F;
                s.charge=action==0?1:0;
                s.ring=action==1?Math.min(1,t*.045F):0;
                s.walkAnimationSpeed=action==2?.83F:0;
                s.walkAnimationPos=t*s.walkAnimationSpeed*(calf?3:1);
                measure(model,s);
                assertTrue(lip>=0&&skull>=0);
                if(s.graze==0)assertEquals(rest,neck.y);
            }
        }
    }
}
