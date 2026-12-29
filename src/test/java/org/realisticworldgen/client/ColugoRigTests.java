package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ColugoRigTests {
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
    @Test void opensFromNeckToTail() {
        var m=new ColugoRenderer.Model(ColugoRenderer.Model.layer().bakeRoot());
        var s=new ColugoRenderer.State();
        s.fly=1;
        for(int i=0;i<75;i++) {
            s.ageInTicks=i;m.setupAnim(s);
            assertTrue(edge(0,1,m.body,m.web_r)>9);
            assertTrue(edge(0,-1,m.body,m.web_l)>9);
            assertTrue(edge(2,1,m.body,m.rudder)>8);
        }
    }
    @Test void pawsReachBarkAsMembranesFold() {
        var m=new ColugoRenderer.Model(ColugoRenderer.Model.layer().bakeRoot());
        var s=new ColugoRenderer.State();
        m.setupAnim(s);
        assertEquals(-Math.PI/2,m.body.xRot,.01);
        assertTrue(edge(2,-1,m.body,m.brace_r)>3.5);
        assertTrue(edge(2,-1,m.body,m.brace_l)>3.5);
        assertTrue(edge(0,-1,m.body,m.web_l)<5);
        assertTrue(edge(0,1,m.body,m.web_r)<5);
    }
    @Test void browsingReachesLeavesWithoutRollingOffTheBark() {
        var m=new ColugoRenderer.Model(ColugoRenderer.Model.layer().bakeRoot());
        var s=new ColugoRenderer.State();
        for(int i=0;i<96;i++) {
            s.ageInTicks=i;
            s.feed=0;
            m.setupAnim(s);
            float pitch=m.head.xRot;
            float paw=edge(2,-1,m.body,m.brace_r);
            s.feed=1;
            m.setupAnim(s);
            assertTrue(m.head.xRot>pitch+.3F);
            assertEquals(-Math.PI/2,m.body.xRot,.01);
            assertEquals(paw,edge(2,-1,m.body,m.brace_r),.001);
            float muzzle=24+edge(1,-1,m.body,m.head,m.snout);
            assertTrue(muzzle>=16&&muzzle<16.4F,"muzzle at the underside of the leaf");
            s.landed=true;
            m.setupAnim(s);
            float grounded=m.head.xRot;
            s.feed=0;
            m.setupAnim(s);
            assertEquals(grounded,m.head.xRot);
            s.landed=false;
        }
    }
    @Test void tuckedLandingKeepsTailAboveGround() {
        var m=new ColugoRenderer.Model(ColugoRenderer.Model.layer().bakeRoot());
        var s=new ColugoRenderer.State();
        s.landed=true;
        for(int i=0;i<80;i++) {
            s.ageInTicks=i;m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.25);
        }
    }
}
