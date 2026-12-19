package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HatchetfishRigTests {
    private static float edge(int axis,float sign,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] max={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            if(!path.isEmpty())return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                max[0]=Math.max(max[0],sign*p.get(axis));
            }
        });
        return max[0];
    }
    @Test void counterlightFollowsBody() {
        var m=new HatchetfishRenderer.Model(HatchetfishRenderer.Model.layer().bakeRoot());
        var s=new HatchetfishRenderer.State();
        var light=new HatchetfishRenderer.Lamps(HatchetfishRenderer.Lamps.layer().bakeRoot());
        s.phase=1.3F;
        for(int i=0;i<45;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            light.setupAnim(s);
            assertEquals(m.body.xRot,light.body.xRot,.0001);
            assertEquals(m.body.yRot,light.body.yRot,.0001);
            assertEquals(m.body.zRot,light.body.zRot,.0001);
            assertEquals(edge(1,1,m.body),edge(1,1,light.body),.06);
        }
    }
    @Test void forkedTail() {
        var m=new HatchetfishRenderer.Model(HatchetfishRenderer.Model.layer().bakeRoot());
        var s=new HatchetfishRenderer.State();
        s.ageInTicks=5.36F;
        m.setupAnim(s);
        assertTrue(m.fork.yRot>.4&&m.lower.yRot>.4);
        assertTrue(m.fork.xRot>.41&&m.lower.xRot<-.41);
    }
    @Test void risingJaw() {
        var m=new HatchetfishRenderer.Model(HatchetfishRenderer.Model.layer().bakeRoot());
        var s=new HatchetfishRenderer.State();
        m.setupAnim(s);
        assertTrue(m.jaw.xRot<-.34);
        float a=m.jaw.xRot;
        s.ageInTicks=8;
        m.setupAnim(s);
        assertTrue(m.jaw.xRot<a-.04);
    }
}
