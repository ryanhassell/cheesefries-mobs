package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BobbitWormRigTests {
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
    @Test void fiveFeelersOnly() {
        var m=new BobbitWormRenderer.Model(BobbitWormRenderer.Model.layer().bakeRoot());
        var s=new BobbitWormRenderer.State();
        s.sand=true;
        for(int i=0;i<65;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            for(var tip:new ModelPart[]{m.crown,m.inner_r,m.inner_l,m.outer_r,m.outer_l})
                assertTrue(edge(1,-1,m.base,m.neck,m.head,tip)>-23.6);
            for(var jaw:new ModelPart[]{m.blade_r,m.blade_l})
                assertTrue(edge(1,-1,m.base,m.neck,m.head,jaw)<-24,"Exposed jaw "+edge(1,-1,m.base,m.neck,m.head,jaw));
        }
    }
    @Test void rapidClosure() {
        var m=new BobbitWormRenderer.Model(BobbitWormRenderer.Model.layer().bakeRoot());
        var s=new BobbitWormRenderer.State();
        s.sand=true;
        s.step=3;
        m.setupAnim(s);
        assertTrue(m.blade_l.zRot<-1&&m.blade_r.zRot>1);
        s.step=5;
        m.setupAnim(s);
        assertTrue(m.blade_l.zRot>0&&m.blade_r.zRot<0);
    }
    @Test void noSandNoBurrow() {
        var m=new BobbitWormRenderer.Model(BobbitWormRenderer.Model.layer().bakeRoot());
        var s=new BobbitWormRenderer.State();
        m.setupAnim(s);
        assertTrue(edge(1,-1,m.base)>-8);
        s.sand=true;
        m.setupAnim(s);
        assertTrue(edge(1,-1,m.base)<-17);
    }
}
