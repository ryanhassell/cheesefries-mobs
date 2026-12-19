package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OkapiRigTests {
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
    @Test void heldPoseIgnoresLookWalkAndClock() {
        var m=new OkapiRenderer.Model(OkapiRenderer.Model.layer().bakeRoot());
        var s=new OkapiRenderer.State();
        s.grounded=true;
        s.still=1;
        m.setupAnim(s);
        var all=m.body.getAllParts();
        var pose=all.stream().map(p->p.storePose()).toList();
        for(int frame=0;frame<100;frame++) {
            s.ageInTicks=frame;
            s.walkAnimationSpeed=.8F;
            s.walkAnimationPos=frame*.4F;
            s.yRot=frame-50;
            m.setupAnim(s);
            for(int i=0;i<all.size();i++) {
                var a=pose.get(i);
                var b=all.get(i).storePose();
                assertEquals(a.x(),b.x(),0F);
                assertEquals(a.y(),b.y(),0F);
                assertEquals(a.z(),b.z(),0F);
                assertEquals(a.xRot(),b.xRot(),0F);
                assertEquals(a.yRot(),b.yRot(),0F);
                assertEquals(a.zRot(),b.zRot(),0F);
            }
        }
    }
    @Test void browseLiftsNose() {
        var m=new OkapiRenderer.Model(OkapiRenderer.Model.layer().bakeRoot());
        var s=new OkapiRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        float rest=edge(1,-1,m.body,m.neck,m.head,m.muzzle);
        s.reach=1;
        m.setupAnim(s);
        assertTrue(edge(1,-1,m.body,m.neck,m.head,m.muzzle)>rest+3);
        assertEquals(24,edge(1,1,m.body),.025);
    }
    @Test void slipKeepsFootOnGround() {
        var m=new OkapiRenderer.Model(OkapiRenderer.Model.layer().bakeRoot());
        var s=new OkapiRenderer.State();
        s.grounded=true;
        s.walkAnimationSpeed=.66F;
        for(int i=0;i<80;i++) {
            s.walkAnimationPos=i*.15F;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.025);
        }
    }
}
