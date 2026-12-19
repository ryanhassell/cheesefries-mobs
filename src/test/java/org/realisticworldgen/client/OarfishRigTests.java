package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OarfishRigTests {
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
    @Test void hangsAroundCentre() {
        var m=new OarfishRenderer.Model(OarfishRenderer.Model.layer().bakeRoot());
        var s=new OarfishRenderer.State();
        s.hang=1;
        for(int i=0;i<60;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            assertTrue(edge(1,-1,m.front,m.head)>21);
            assertTrue(edge(1,1,m.front,m.mid,m.rear,m.tail,m.tip)>53);
            var stack=new PoseStack();
            m.front.translateAndRotate(stack);
            var pivot=stack.last().pose().transformPosition(new Vector3f(0,0,1.5F)).mul(16);
            assertEquals(0,pivot.x(),.01);
            assertEquals(0,pivot.z(),.01);
            assertEquals(16,pivot.y(),.01);
        }
    }
    @Test void travelsToTail() {
        var m=new OarfishRenderer.Model(OarfishRenderer.Model.layer().bakeRoot());
        var s=new OarfishRenderer.State();
        m.setupAnim(s);
        assertTrue(m.wave2.zRot>.31F&&m.wave5.zRot<-.31F);
        s.ageInTicks=3.74F;
        m.setupAnim(s);
        assertTrue(m.wave1.zRot<-.39F&&m.wave4.zRot>.39F);
    }
    @Test void spreadsStreamers() {
        var m=new OarfishRenderer.Model(OarfishRenderer.Model.layer().bakeRoot());
        var s=new OarfishRenderer.State();
        m.setupAnim(s);
        float aft=edge(2,1,m.front,m.head,m.oar_r);
        assertTrue(aft>-21);
        assertTrue(m.oar_l.zRot*m.oar_r.zRot<0&&m.streamer.xRot<m.plume.xRot);
    }
}
