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
    // Test baked faces so a zero-size box with a nonzero deformation cannot pass.
    private static void flat(ModelPart part,int axis) {
        int[] sides={0,0};
        part.visit(new PoseStack(),(pose,path,i,cube)->{
            float coordinate=Float.NaN;
            for(var face:cube.polygons) {
                var vertices=face.vertices();
                var a=vertices[0];
                var b=vertices[1];
                var d=vertices[3];
                var ab=new Vector3f(b.worldX()-a.worldX(),b.worldY()-a.worldY(),b.worldZ()-a.worldZ());
                var ad=new Vector3f(d.worldX()-a.worldX(),d.worldY()-a.worldY(),d.worldZ()-a.worldZ());
                float winding=ab.cross(ad).get(axis);
                if(winding!=0)sides[winding>0?1:0]++;
                for(var v:vertices) {
                    float at=axis==0?v.worldX():v.worldY();
                    if(Float.isNaN(coordinate))coordinate=at;
                    assertEquals(coordinate,at,.000001F);
                }
            }
        });
        assertArrayEquals(new int[]{1,1},sides);
    }
    @Test void fourIndependentLobes() {
        var m=new LungfishRenderer.Model(LungfishRenderer.Model.layer().bakeRoot());
        var s=new LungfishRenderer.State();
        flat(m.fin,0);
        flat(m.crest,0);
        flat(m.paddle_l,1);
        flat(m.paddle_r,1);
        flat(m.pelvic_l,1);
        flat(m.pelvic_r,1);
        s.ageInTicks=8;
        m.setupAnim(s);
        assertTrue(m.paddle_r.xRot<m.paddle_l.xRot);
        assertTrue(m.paddle_r.yRot>-m.paddle_l.yRot);
        assertTrue(m.pelvic_r.yRot<-m.pelvic_l.yRot);
    }
}
