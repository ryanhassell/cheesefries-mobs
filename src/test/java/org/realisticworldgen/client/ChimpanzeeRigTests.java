package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChimpanzeeRigTests {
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
    @Test void knucklesAndHindFeetCarryTheStride() {
        var model=new ChimpanzeeRenderer.Model(ChimpanzeeRenderer.Model.layer().bakeRoot());
        var state=new ChimpanzeeRenderer.State();
        state.walkAnimationSpeed=1;
        for(int i=0;i<=100;i++) {
            state.walkAnimationPos=i*2.1F/100;
            model.setupAnim(state);
            float lowest=0;
            for(int side=0;side<2;side++) {
                float hand=bottom(model.body,model.shoulder,model.legs[side],model.hands[side]);
                float foot=bottom(model.body,model.legs[2+side]);
                lowest=Math.max(lowest,Math.max(hand,foot));
            }
            assertEquals(24,lowest,.025,"ground at "+i);
        }
    }
    @Test void alternateHandsStrikeTheBark() {
        var model=new ChimpanzeeRenderer.Model(ChimpanzeeRenderer.Model.layer().bakeRoot());
        var state=new ChimpanzeeRenderer.State();
        state.rise=1;
        for(int tick:new int[]{9,14,21,31,37,42}) {
            state.beat=tick;
            model.setupAnim(state);
            int side=org.realisticworldgen.fabric.fauna.DrumPattern.stroke(tick)==1?0:1;
            float reach=extent(true,model.body,model.shoulder,model.legs[side],model.hands[side]);
            float waiting=extent(true,model.body,model.shoulder,model.legs[1-side],model.hands[1-side]);
            assertEquals(8,reach,.18,"strike "+tick+" resting "+waiting);
            assertTrue(waiting<reach-1);
            for(int i=2;i<4;i++)assertEquals(24,bottom(model.body,model.legs[i]),.1);
        }
    }
    @Test void callLiftsTheChinAndFreesBothArms() {
        var model=new ChimpanzeeRenderer.Model(ChimpanzeeRenderer.Model.layer().bakeRoot());
        var state=new ChimpanzeeRenderer.State();
        state.rise=1;
        state.answering=true;
        model.setupAnim(state);
        assertTrue(model.body.xRot+model.head.xRot<-.2F);
        for(int i=0;i<2;i++)assertTrue(bottom(model.body,model.shoulder,model.legs[i],model.hands[i])<22);
    }
}
