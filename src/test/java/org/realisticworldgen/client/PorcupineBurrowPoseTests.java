package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PorcupineBurrowPoseTests {
    private final PorcupineRenderer.Model model=new PorcupineRenderer.Model(PorcupineRenderer.Model.layer().bakeRoot());
    private final PorcupineRenderer.State state=new PorcupineRenderer.State();

    @Test void foldedQuillsFitTheMouthAndTheBodySettlesOnSupportedFeet() {
        for(int i=0;i<=240;i++) {
            state.ageInTicks=i*.5F;
            state.tuck=Math.clamp(Math.min(i,240-i)/16F,0,1);
            state.doze=Math.clamp(Math.min(i-42,198-i)/26F,0,1);
            state.backing=i>=16&&i<42;
            state.walkAnimationSpeed=state.backing||i>=198&&i<224?.51F:0;
            state.walkAnimationPos=i*.05F;
            model.setupAnim(state);
            float[] extent={0,0,0};
            model.body.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                    assertTrue(p.y<=24.003F,()->path+" below ground at "+state.ageInTicks);
                    if(path.startsWith("/arm")||path.startsWith("/leg"))extent[0]=Math.max(extent[0],p.y);
                    if(p.z>5.44F) {
                        assertTrue(p.y>8,"quill against roof");
                        extent[1]=Math.max(extent[1],Math.abs(p.x));
                    }
                    if(path.endsWith("nose"))extent[2]=Math.max(extent[2],p.y);
                }
            });
            assertEquals(24,extent[0],.02);
            if(state.tuck==1)assertTrue(extent[1]>0&&extent[1]<5.4F,"folded width");
            if(state.doze==1)assertTrue(extent[2]>23,"nose up");
        }
    }

    @Test void defensiveFanOverridesAnyLeftoverRestBlend() {
        state.fan=state.rattle=1;
        state.ageInTicks=52;
        model.setupAnim(state);
        float y=model.body.y,head=model.head.xRot,flank=model.flanks[0].yRot,tail=model.tail.xRot;
        state.tuck=state.doze=1;
        model.setupAnim(state);
        assertEquals(y,model.body.y);
        assertEquals(head,model.head.xRot);
        assertEquals(flank,model.flanks[0].yRot);
        assertEquals(tail,model.tail.xRot);
    }
}
