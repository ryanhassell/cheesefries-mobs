package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SailfishRigTests {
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
    @Test void foldInsideTheBack() {
        var m=new SailfishRenderer.Model(SailfishRenderer.Model.layer().bakeRoot());
        var s=new SailfishRenderer.State();
        m.setupAnim(s);
        float top=edge(1,-1,m.body,m.sail);
        assertTrue(edge(1,1,m.body,m.sail)<17);
        s.fan=1;
        m.setupAnim(s);
        assertTrue(edge(1,-1,m.body,m.sail)>top+9);
        assertEquals(1,m.canvas.yScale,.001);
        assertEquals(1,m.sheet.yScale,.001);
    }
    @Test void hingeStaysUnderSailSeam() {
        var m=new SailfishRenderer.Model(SailfishRenderer.Model.layer().bakeRoot());
        var s=new SailfishRenderer.State();
        s.bank=1;
        s.fan=1;
        m.setupAnim(s);
        assertEquals(m.canvas.z+3.68,m.aft.z,.001);
        assertEquals(2.95,m.sheet.z,.001);
        assertTrue(m.body.zRot<-.35&&m.fin_r.yRot<-m.fin_l.yRot);
    }
    @Test void forkBeatLagsTail() {
        var m=new SailfishRenderer.Model(SailfishRenderer.Model.layer().bakeRoot());
        var s=new SailfishRenderer.State();
        s.ageInTicks=6;
        m.setupAnim(s);
        assertTrue(m.wrist.yRot>0&&m.upper.yRot<0);
        assertEquals(m.upper.yRot,m.lower.yRot,.001);
        assertTrue(m.upper.xRot>.7&&m.lower.xRot<-.7);
    }
}
