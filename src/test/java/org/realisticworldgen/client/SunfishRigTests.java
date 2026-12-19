package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SunfishRigTests {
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
    @Test void rollsToBask() {
        var m=new SunfishRenderer.Model(SunfishRenderer.Model.layer().bakeRoot());
        var s=new SunfishRenderer.State();
        m.setupAnim(s);
        float up=edge(1,-1,m.body);
        assertTrue(up>8);
        s.roll=1;
        m.setupAnim(s);
        assertTrue(edge(1,-1,m.body)<up-9);
        float span=edge(0,1,m.body)+edge(0,-1,m.body);
        assertTrue(span>40&&span<46,"Folded fin span "+span);
    }
    @Test void pairedFins() {
        var m=new SunfishRenderer.Model(SunfishRenderer.Model.layer().bakeRoot());
        var s=new SunfishRenderer.State();
        s.ageInTicks=7.5F;
        m.setupAnim(s);
        assertTrue(m.dorsal.zRot<-.4&&m.anal.zRot>.4);
        assertTrue(m.sail.zRot<-.18&&m.point.zRot>.18);
    }
    @Test void foldsFins() {
        var m=new SunfishRenderer.Model(SunfishRenderer.Model.layer().bakeRoot());
        var s=new SunfishRenderer.State();
        s.ageInTicks=4;
        m.setupAnim(s);
        float fin=m.fin_r.yRot;
        s.roll=1;
        m.setupAnim(s);
        assertTrue(m.fin_r.yRot<fin-.24&&m.fin_l.yRot<-.5);
    }
}
