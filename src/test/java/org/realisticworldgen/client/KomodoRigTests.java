package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KomodoRigTests {
    private static float edge(int axis,float sign,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] max={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                max[0]=Math.max(max[0],sign*p.get(axis));
            }
        });
        return max[0];
    }
    private final KomodoRenderer.Model model=new KomodoRenderer.Model(KomodoRenderer.Model.layer().bakeRoot());
    private final KomodoRenderer.State state=new KomodoRenderer.State();
    @Test void paperTongueRetractsBeforeBite() {
        state.ageInTicks=10;
        model.setupAnim(state);
        assertTrue(model.tongue.visible&&model.tongue.zScale>.95F);
        float up=edge(1,-1,model.body,model.neck,model.head,model.tongue);
        float down=edge(1,1,model.body,model.neck,model.head,model.tongue);
        assertTrue(up+down<2);
        model.tongue.visit(new PoseStack(),(pose,path,index,cube)->assertEquals(cube.minY,cube.maxY,.001));
        state.gape=1;
        model.setupAnim(state);
        assertFalse(model.tongue.visible);
        assertTrue(model.jaw.xRot>.46F);
        state.snap=1;
        model.setupAnim(state);
        assertTrue(model.jaw.xRot<.03F);
    }
    @Test void clawsStayOnTheSand() {
        state.grounded=true;
        state.walkAnimationSpeed=1;
        for(int frame=0;frame<96;frame++) {
            state.ageInTicks=frame;
            state.walkAnimationPos=frame*.23F;
            model.setupAnim(state);
            assertEquals(24,edge(1,1,model.body),.25);
            for(var pair:new ModelPart[][]{{model.arm_r,model.foot_r},{model.arm_l,model.foot_l},
                    {model.thigh_r,model.paw_r},{model.thigh_l,model.paw_l}}) {
                float sole=edge(1,1,model.body,pair[0],pair[1],pair[1].getChild("claws"));
                assertTrue(sole>23.15F&&sole<=24.1F,"frame "+frame+" foot "+sole);
            }
        }
    }
    @Test void followsTheScent() {
        state.ageInTicks=5;
        model.setupAnim(state);
        float clear=edge(1,1,model.body,model.neck,model.head);
        state.trail=1;
        model.setupAnim(state);
        assertTrue(edge(1,1,model.body,model.neck,model.head)>clear+1);
        assertTrue(model.tongue.visible);
    }
}
