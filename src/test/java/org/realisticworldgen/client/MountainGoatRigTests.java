package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MountainGoatRigTests {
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
    @Test void transfersWeightAcrossLedge() {
        var m=new MountainGoatRenderer.Model(MountainGoatRenderer.Model.layer().bakeRoot());
        var s=new MountainGoatRenderer.State();
        s.grounded=true;
        s.lean=1;
        s.walkAnimationPos=2;
        m.setupAnim(s);
        assertTrue(m.fore_r.zRot>.1&&m.fore_l.zRot<-.19);
        assertEquals(24,edge(1,1,m.body),.02);
    }
    @Test void pushesFromHindLegs() {
        var m=new MountainGoatRenderer.Model(MountainGoatRenderer.Model.layer().bakeRoot());
        var s=new MountainGoatRenderer.State();
        s.spring=1;
        m.setupAnim(s);
        assertTrue(m.hind_r.xRot>.8&&m.fore_r.xRot<-.4);
        assertTrue(m.neck.xRot>1.23);
    }
    @Test void kidHasShorterStrideAndSeparateHead() {
        var m=new MountainGoatRenderer.Model(MountainGoatRenderer.Model.layer().bakeRoot());
        var s=new MountainGoatRenderer.State();
        var kid=new MountainGoatRenderer.Model(MountainGoatRenderer.Model.kid().bakeRoot());
        s.grounded=true;
        s.isBaby=true;
        kid.setupAnim(s);
        assertTrue(kid.young&&kid.beard==null&&kid.horn_r==null&&kid.neck!=null);
        assertEquals(24,edge(1,1,kid.body,kid.fore_l),.04);
        s.spring=1;
        m.setupAnim(s);
        kid.setupAnim(s);
        assertTrue(kid.fore_r.xRot<m.fore_r.xRot-.08);
    }
}
