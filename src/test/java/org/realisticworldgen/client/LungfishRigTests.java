package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LungfishRigTests {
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
    @Test void lipsBreakWaterForOneBreath() {
        var m=new LungfishRenderer.Model(LungfishRenderer.Model.layer().bakeRoot());
        var s=new LungfishRenderer.State();
        m.setupAnim(s);
        float rest=edge(1,-1,m.body,m.head);
        s.pitch=1;
        s.gape=1;
        m.setupAnim(s);
        assertTrue(edge(1,-1,m.body,m.head)>rest+4);
        assertTrue(m.jaw.xRot>.32F&&m.head.xRot<-.27F);
        assertTrue(m.fin.xRot>0);
    }
    @Test void tailLagsBehindTheBody() {
        var m=new LungfishRenderer.Model(LungfishRenderer.Model.layer().bakeRoot());
        var s=new LungfishRenderer.State();
        s.ageInTicks=7;
        m.setupAnim(s);
        assertTrue(m.tail.yRot>0&&m.fin.yRot<0);
        s.ageInTicks=14;
        m.setupAnim(s);
        assertTrue(m.fin.yRot>.16F);
    }
    @Test void fourIndependentLobes() {
        var m=new LungfishRenderer.Model(LungfishRenderer.Model.layer().bakeRoot());
        var s=new LungfishRenderer.State();
        FinPlaneTests.flat(m.fin,0);
        FinPlaneTests.flat(m.crest,0);
        FinPlaneTests.flat(m.paddle_l,1);
        FinPlaneTests.flat(m.paddle_r,1);
        FinPlaneTests.flat(m.pelvic_l,1);
        FinPlaneTests.flat(m.pelvic_r,1);
        s.ageInTicks=8;
        m.setupAnim(s);
        assertTrue(m.paddle_r.xRot<m.paddle_l.xRot);
        assertTrue(m.paddle_r.yRot>-m.paddle_l.yRot);
        assertTrue(m.pelvic_r.yRot<-m.pelvic_l.yRot);
    }
}
