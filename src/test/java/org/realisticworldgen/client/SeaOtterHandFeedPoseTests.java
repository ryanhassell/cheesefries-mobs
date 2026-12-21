package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.SeaOtter;

import static org.junit.jupiter.api.Assertions.*;

class SeaOtterHandFeedPoseTests {
    private static Vector3f centre(ModelPart a,ModelPart b) {
        var stack=new PoseStack();
        a.translateAndRotate(stack);
        var point=new Vector3f();
        b.visit(stack,(pose,path,index,cube)->{
            if(index==0)pose.pose().transformPosition((cube.minX+cube.maxX)/32,(cube.minY+cube.maxY)/32,
                    (cube.minZ+cube.maxZ)/32,point);
        });
        return point.mul(16);
    }

    @Test void aSingleUrchinTurnsBetweenThePawsThenDisappears() {
        var root=SeaOtterModel.createBodyLayer().bakeRoot();
        var model=new SeaOtterModel(root);
        var body=root.getChild("body");
        var held=body.getChild("held");
        var s=new SeaOtterRenderState();
        s.back=1;
        s.prey=SeaOtter.Prey.URCHIN.drawn();
        float min=1,max=-1;
        for(int tick=1;tick<=SeaOtter.EAT_OPENED;tick++) {
            s.eat=Math.min(1,tick*.08F);
            s.ageInTicks=tick;
            model.setupAnim(s);
            assertTrue(held.visible&&held.getChild("urchin").visible);
            assertFalse(held.getChild("clam").visible||held.getChild("crab").visible);
            min=Math.min(min,held.yRot);
            max=Math.max(max,held.yRot);
            if(tick>=13) {
                var food=centre(held,held.getChild("urchin"));
                var left=centre(body.getChild("arm_l"),body.getChild("arm_l").getChild("paw_l"));
                var right=centre(body.getChild("arm_r"),body.getChild("arm_r").getChild("paw_r"));
                assertTrue(left.x<food.x&&right.x>food.x);
                assertTrue(left.distance(food)<4.5F&&right.distance(food)<4.5F,"paw reach "+left.distance(food));
            }
        }
        assertTrue(max-min>.35F);
        s.prey=SeaOtter.Prey.NONE.drawn();
        model.setupAnim(s);
        assertFalse(held.visible);
    }
}
