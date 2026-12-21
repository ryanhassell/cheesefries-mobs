package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CapybaraSurfacePoseTests {
    @Test void swimmingMuzzleClearsTheEscapeWaterlineWithoutTheBathPose() {
        var model=new CapybaraRenderer.Model(CapybaraRenderer.Model.layer().bakeRoot());
        var state=new CapybaraRenderer.State();
        var stack=new PoseStack();
        state.wet=1;
        for(int tilt:new int[]{-12,12})for(int yaw:new int[]{-26,26})for(int tick=0;tick<80;tick++) {
            state.ageInTicks=tick;
            state.xRot=tilt;
            state.yRot=yaw;
            model.setupAnim(state);
            stack.pushPose();
            model.body.translateAndRotate(stack);
            model.chest.translateAndRotate(stack);
            model.head.translateAndRotate(stack);
            model.muzzle.translateAndRotate(stack);
            var nose=stack.last().pose().transformPosition(0,-2F/16,-4.9F/16,new Vector3f());
            stack.popPose();
            assertTrue(1.5F-nose.y>.51F,"nose reaches the surface");
        }
    }
}
