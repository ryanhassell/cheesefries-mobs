package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CassowaryRigTests {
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
    @Test void stripedChickHasShorterLegsAndNoCasque() {
        var m=new CassowaryRenderer.Model(CassowaryRenderer.Model.layer().bakeRoot());
        var s=new CassowaryRenderer.State();
        var chick=new CassowaryRenderer.Model(CassowaryRenderer.Model.chick().bakeRoot());
        assertNull(chick.casque);
        assertNotNull(m.casque);
        m.setupAnim(s);
        chick.setupAnim(s);
        assertTrue(edge(1,-1,m.body)>edge(1,-1,chick.body)+11);
        assertTrue(edge(1,-1,chick.body)>-11);
    }
    @Test void warningDipsHeadAndMovesWattles() {
        var m=new CassowaryRenderer.Model(CassowaryRenderer.Model.layer().bakeRoot());
        var s=new CassowaryRenderer.State();
        m.setupAnim(s);
        float atRest=m.wattle_r.xRot;
        float before=edge(2,-1,m.body,m.neck,m.head);
        s.guard=s.boom=1;
        m.setupAnim(s);
        assertTrue(atRest-m.wattle_r.xRot>.49F);
        assertTrue(edge(2,-1,m.body,m.neck,m.head)>before+2);
    }
    @Test void bothGaitsStayGrounded() {
        var m=new CassowaryRenderer.Model(CassowaryRenderer.Model.layer().bakeRoot());
        var s=new CassowaryRenderer.State();
        var chick=new CassowaryRenderer.Model(CassowaryRenderer.Model.chick().bakeRoot());
        for(int i=0;i<112;i++) {
            s.ageInTicks=i;
            s.walkAnimationPos=i*.17F;
            s.walkAnimationSpeed=.74F;
            m.setupAnim(s);
            chick.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.08);
            assertEquals(24,edge(1,1,chick.body),.08);
        }
    }
}
