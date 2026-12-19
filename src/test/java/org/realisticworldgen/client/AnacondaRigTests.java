package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnacondaRigTests {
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
    private final AnacondaRenderer.Model model=new AnacondaRenderer.Model(AnacondaRenderer.Model.layer().bakeRoot());
    private final AnacondaRenderer.State state=new AnacondaRenderer.State();
    @Test void headRisesBeforeStrike() {
        model.setupAnim(state);
        float low=fore();
        state.lift=1;
        model.setupAnim(state);
        assertTrue(fore()>low+4);
    }
    private float fore() {
        return edge(1,-1,model.body,model.breast,model.rise,model.neck,model.throat,model.head);
    }
    @Test void coilCentresOnPrey() {
        state.ring=1;
        state.reach=1;
        model.setupAnim(state);
        float right=edge(0,1,model.body);
        float left=edge(0,-1,model.body);
        float front=edge(2,-1,model.body);
        float back=edge(2,1,model.body);
        assertTrue(left>13&&right>13&&Math.abs(right-left)<3,"ring "+left+" "+right);
        assertEquals(-16,(back-front)/2,2);
        assertTrue(front+back>28&&front+back<37);
    }
    @Test void travellingWaveAndFullStomach() {
        state.walkAnimationSpeed=1;
        state.ageInTicks=14;
        model.setupAnim(state);
        float fore=model.breast.yRot;
        float tail=model.tail.yRot;
        state.ageInTicks=47;
        state.meal=1;
        model.setupAnim(state);
        assertTrue(model.breast.yRot*fore<0&&model.tail.yRot*tail<0);
        assertTrue(model.waist.xScale>1.25);
        assertEquals(1,model.waist.xScale*model.flank.xScale,.001);
        assertEquals(1,model.waist.zScale,.001);
    }
}
