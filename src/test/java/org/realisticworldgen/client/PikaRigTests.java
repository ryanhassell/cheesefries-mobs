package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PikaRigTests {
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
    @Test void clipsLow() {
        var m=new PikaRenderer.Model(PikaRenderer.Model.layer().bakeRoot());
        var s=new PikaRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        float high=edge(1,1,m.body,m.head);
        s.nibble=1;
        m.setupAnim(s);
        float low=edge(1,1,m.body,m.head);
        assertTrue(low>high+.8&&low<24.2,"clip "+high+" "+low);
    }
    @Test void hindFeetSweepBack() {
        var m=new PikaRenderer.Model(PikaRenderer.Model.layer().bakeRoot());
        var s=new PikaRenderer.State();
        m.setupAnim(s);
        assertTrue(m.hind_r.xRot>.55&&m.fore_r.xRot<-.25);
    }
    @Test void plantsAllPaws() {
        var m=new PikaRenderer.Model(PikaRenderer.Model.layer().bakeRoot());
        var s=new PikaRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        assertEquals(24,edge(1,1,m.body,m.fore_r),.43);
        assertEquals(24,edge(1,1,m.body,m.hind_r),.43);
    }
}
