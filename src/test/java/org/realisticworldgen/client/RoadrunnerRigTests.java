package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoadrunnerRigTests {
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
    @Test void brakesWithTail() {
        var m=new RoadrunnerRenderer.Model(RoadrunnerRenderer.Model.layer().bakeRoot());
        var s=new RoadrunnerRenderer.State();
        s.brake=1;
        m.setupAnim(s);
        float lift=edge(1,-1,m.body,m.tail);
        s.brake=0;
        s.run=1;
        m.setupAnim(s);
        assertTrue(lift>edge(1,-1,m.body,m.tail)+3);
    }
    @Test void extendsNeckIntoStride() {
        var m=new RoadrunnerRenderer.Model(RoadrunnerRenderer.Model.layer().bakeRoot());
        var s=new RoadrunnerRenderer.State();
        m.setupAnim(s);
        float bill=edge(2,-1,m.body,m.neck,m.head,m.bill);
        s.ageInTicks=1.51F;
        s.grounded=true;
        s.run=1;
        m.setupAnim(s);
        assertTrue(edge(2,-1,m.body,m.neck,m.head,m.bill)>bill+1);
        assertTrue(m.leg_r.xRot<-.75&&m.leg_l.xRot>.75);
        assertEquals(24,edge(1,1,m.body),.01);
    }
    @Test void beatsBothPrimaries() {
        var m=new RoadrunnerRenderer.Model(RoadrunnerRenderer.Model.layer().bakeRoot());
        var s=new RoadrunnerRenderer.State();
        s.spread=1;
        m.setupAnim(s);
        assertTrue(edge(0,1,m.body,m.wing_r,m.fan_r)>10);
        assertTrue(edge(0,-1,m.body,m.wing_l,m.fan_l)>10);
        s.ageInTicks=2;
        m.setupAnim(s);
        float a=edge(1,-1,m.body,m.wing_r,m.fan_r);
        float b=edge(1,-1,m.body,m.wing_l,m.fan_l);
        s.ageInTicks=6;
        m.setupAnim(s);
        assertTrue(a>edge(1,-1,m.body,m.wing_r,m.fan_r)+9);
        assertTrue(b>edge(1,-1,m.body,m.wing_l,m.fan_l)+9);
    }
}
