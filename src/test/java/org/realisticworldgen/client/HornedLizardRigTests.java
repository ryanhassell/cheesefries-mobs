package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HornedLizardRigTests {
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
    @Test void lowOnAllFours() {
        var m=new HornedLizardRenderer.Model(HornedLizardRenderer.Model.layer().bakeRoot());
        var s=new HornedLizardRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        assertEquals(24,edge(1,1,m.body),.01);
    }
    @Test void shufflesSideToSide() {
        var m=new HornedLizardRenderer.Model(HornedLizardRenderer.Model.layer().bakeRoot());
        var s=new HornedLizardRenderer.State();
        s.buried=.5F;
        s.ageInTicks=1.31F;
        m.setupAnim(s);
        assertTrue(m.fore_l.yRot>.65&&m.rear_l.yRot<0);
        s.ageInTicks=3.93F;
        m.setupAnim(s);
        assertTrue(m.fore_r.yRot<-.65&&m.rear_r.yRot>0);
    }
    @Test void eyesClearTheSand() {
        var m=new HornedLizardRenderer.Model(HornedLizardRenderer.Model.layer().bakeRoot());
        var s=new HornedLizardRenderer.State();
        s.grounded=true;
        s.buried=1;
        m.setupAnim(s);
        assertTrue(m.body.y-1.5>24,"Back exposed "+m.body.y);
        assertTrue(edge(1,-1,m.body,m.head,m.horn_r)>-21);
        var pose=new PoseStack();
        m.body.translateAndRotate(pose);
        m.head.translateAndRotate(pose);
        float y=pose.last().pose().transformPosition(new Vector3f(3.5F,-.69F,-3.45F).div(16)).y()*16;
        assertTrue(y<24,"Covered eyes "+y);
    }
}
