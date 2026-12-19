package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JerboaRigTests {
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
    @Test void bothFeetPlanted() {
        var m=new JerboaRenderer.Model(JerboaRenderer.Model.layer().bakeRoot());
        var s=new JerboaRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        assertEquals(24,edge(1,1,m.body,m.hip_r,m.shin_r,m.foot_r),.01);
        assertEquals(24,edge(1,1,m.body,m.hip_l,m.shin_l,m.foot_l),.01);
    }
    @Test void unfoldsHocks() {
        var m=new JerboaRenderer.Model(JerboaRenderer.Model.layer().bakeRoot());
        var s=new JerboaRenderer.State();
        m.setupAnim(s);
        float knee=m.shin_l.xRot;
        s.spring=1;
        m.setupAnim(s);
        assertTrue(m.shin_l.xRot<knee-.9F&&m.foot_l.xRot>.8F&&m.foot_r.xRot>.9F);
    }
    @Test void countersEachTurn() {
        var m=new JerboaRenderer.Model(JerboaRenderer.Model.layer().bakeRoot());
        var s=new JerboaRenderer.State();
        s.spring=1;
        s.bank=1;
        m.setupAnim(s);
        assertTrue(m.tail.yRot<-.32F&&m.brush.yRot<-.26F);
        s.bank=-1;
        m.setupAnim(s);
        assertTrue(m.tail.yRot>.32F&&m.brush.yRot>.26F);
    }
}
