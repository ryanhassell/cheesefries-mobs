package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.mob.Gait;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class MuskOxFootPoseTests {
    private final PoseStack stack=new PoseStack();
    private final Vector3f point=new Vector3f();
    private final float[] feet=new float[4];

    private void measure(MuskOxModel model,MuskOxRenderState state) {
        Arrays.fill(feet,Float.POSITIVE_INFINITY);
        model.setupAnim(state);
        model.root().visit(stack,(pose,path,index,cube)->{
            float low=Float.POSITIVE_INFINITY;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                low=Math.min(low,Gait.GROUND-16*point.y);
            }
            assertTrue(low>=0,path);
            if(path.endsWith("/hoof"))feet[path.charAt(path.indexOf("thigh")+5)-'0']=low;
        });
    }

    private void transitions(boolean calf) {
        var root=(calf?MuskOxModel.createCalfLayer():MuskOxModel.createBodyLayer()).bakeRoot();
        var model=new MuskOxModel(root,calf);
        var s=new MuskOxRenderState();
        s.isBaby=calf;
        for(int action=0;action<5;action++)for(int i=0;i<=180;i++) {
            float t=i*.5F;
            s.ageInTicks=211.3F*action+t;
            s.individual=action*.17F;
            float blend=Math.clamp(Math.min(t*.06F,(90-t)*.06F),0,1);
            s.graze=action==0?1:action==1?1-blend:0;
            s.ring=action==1?blend:0;
            s.browse=action==2?blend:0;
            s.lick=action>=3?blend:0;
            s.saltLayers=action==4?1:0;
            measure(model,s);
            for(float height:feet)assertTrue(height<.02F,"stationary hoof lifted");
        }
    }

    @Test void adultKeepsAllFourFeetAtGrassHeight() {transitions(false);}
    @Test void calfPlantsTheSoleWithoutBuryingTheCuff() {transitions(true);}

    @Test void walkAndChargeKeepTheirOwnSwingAndFootfallOrder() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?MuskOxModel.createCalfLayer():MuskOxModel.createBodyLayer()).bakeRoot();
            var model=new MuskOxModel(root,calf);
            var dims=calf?MuskOxModel.CALF:MuskOxModel.ADULT;
            var s=new MuskOxRenderState();
            s.isBaby=calf;
            var foot=new Gait.Foot();
            for(boolean charge:new boolean[]{false,true})for(int i=0;i<=160;i++) {
                float t=i*.5F;
                s.ageInTicks=t;
                s.graze=Math.max(0,1-t*.035F);
                s.charge=charge?1:0;
                s.walkAnimationSpeed=charge?.84F:.29F;
                float pos=t*s.walkAnimationSpeed;
                s.walkAnimationPos=pos*(calf?3:1);
                measure(model,s);
                var gait=charge?dims.heavy():dims.plod();
                for(int leg=0;leg<4;leg++) {
                    Gait.path(foot,gait.phase(pos,leg,4),gait.duty(),gait.reach(),1,dims.clear());
                    assertEquals(foot.clearance,feet[leg],.02F);
                }
            }
        }
    }
}
