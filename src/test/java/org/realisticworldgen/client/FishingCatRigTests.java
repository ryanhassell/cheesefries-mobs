package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FishingCatRigTests {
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
    @Test void tapsWithRightForepaw() {
        var m=new FishingCatRenderer.Model(FishingCatRenderer.Model.layer().bakeRoot());
        var s=new FishingCatRenderer.State();
        s.tap=1;
        m.setupAnim(s);
        float reach=edge(2,-1,m.body,m.fore_r,m.paw_r);
        float rest=edge(2,-1,m.body,m.fore_l,m.paw_l);
        assertTrue(reach>rest+1.5,"tap "+reach+" "+rest);
        assertTrue(m.paw_r.xRot>1&&m.fore_r.xRot<-.8);
    }
    @Test void hooksWithLeftAndTurnsTail() {
        var m=new FishingCatRenderer.Model(FishingCatRenderer.Model.layer().bakeRoot());
        var s=new FishingCatRenderer.State();
        s.hook=1;
        m.setupAnim(s);
        assertTrue(m.paw_l.xRot>1.5&&m.fore_l.xRot<-1.2);
        assertTrue(m.tail.yRot>.2&&m.head.yRot>.21);
        assertEquals(0,m.fore_r.xRot,.01);
    }
    @Test void pawsStayGrounded() {
        var m=new FishingCatRenderer.Model(FishingCatRenderer.Model.layer().bakeRoot());
        var s=new FishingCatRenderer.State();
        s.grounded=true;
        for(int i=0;i<90;i++) {
            s.walkAnimationSpeed=.82F;
            s.ageInTicks=i;
            s.walkAnimationPos=i*.17F;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.25);
        }
    }
}
