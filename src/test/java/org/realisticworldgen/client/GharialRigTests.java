package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GharialRigTests {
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
    @Test void muzzleCrossesBothSides() {
        var m=new GharialRenderer.Model(GharialRenderer.Model.layer().bakeRoot());
        var s=new GharialRenderer.State();
        s.swim=1;
        s.sweep=1;
        m.setupAnim(s);
        assertTrue(edge(0,-1,m.body,m.neck,m.head,m.upper,m.nose)>14);
        s.sweep=-1;
        m.setupAnim(s);
        assertTrue(edge(0,1,m.body,m.neck,m.head,m.upper,m.nose)>14);
    }
    @Test void opensWithoutDiggingIntoTheBank() {
        var m=new GharialRenderer.Model(GharialRenderer.Model.layer().bakeRoot());
        var s=new GharialRenderer.State();
        s.grounded=true;
        s.jaw=1;
        s.sweep=1;
        m.setupAnim(s);
        assertTrue(m.lower.xRot>.2F);
        assertEquals(24,edge(1,1,m.body,m.arm_l),.18);
    }
    @Test void hindFeetTrailAndTailWaveTravelsBack() {
        var m=new GharialRenderer.Model(GharialRenderer.Model.layer().bakeRoot());
        var s=new GharialRenderer.State();
        s.swim=1;
        s.walkAnimationSpeed=.84F;
        m.setupAnim(s);
        assertTrue(edge(2,1,m.body,m.leg_l,m.foot_l)>10);
        float tip=m.end.yRot;
        s.ageInTicks=5;
        m.setupAnim(s);
        assertTrue(m.base.yRot*m.end.yRot<0);
        assertTrue(Math.abs(m.end.yRot-tip)>.06F);
    }
}
