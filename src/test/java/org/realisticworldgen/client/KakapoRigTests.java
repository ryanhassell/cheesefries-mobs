package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KakapoRigTests {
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
    @Test void climbStepsAlternate() {
        var m=new KakapoRenderer.Model(KakapoRenderer.Model.layer().bakeRoot());
        var s=new KakapoRenderer.State();
        s.climb=1;
        s.ageInTicks=2.8F;
        m.setupAnim(s);
        assertTrue(m.body.xRot<-1.13F);
        assertTrue(m.leg_r.xRot<m.leg_l.xRot-.5F);
        s.ageInTicks=8.25F;
        m.setupAnim(s);
        assertTrue(m.leg_l.xRot<m.leg_r.xRot-.5F);
    }
    @Test void brakingStrokesStayWide() {
        var m=new KakapoRenderer.Model(KakapoRenderer.Model.layer().bakeRoot());
        var s=new KakapoRenderer.State();
        float min=100,max=-100;
        s.fly=1;
        for(int i=0;i<42;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            assertTrue(edge(0,1,m.body,m.wing_r)>8.2F);
            assertTrue(edge(0,-1,m.body,m.wing_l)>8.2F);
            min=Math.min(min,m.tip_r.zRot);
            max=Math.max(max,m.tip_r.zRot);
        }
        assertTrue(max-min>.46F);
    }
    @Test void hookAndWalkingFeet() {
        var m=new KakapoRenderer.Model(KakapoRenderer.Model.layer().bakeRoot());
        var s=new KakapoRenderer.State();
        assertTrue(m.bill.hasChild("hook"));
        s.landed=true;
        for(int i=0;i<90;i++) {
            s.ageInTicks=i;
            s.walkAnimationSpeed=.65F;
            s.walkAnimationPos=i*.13F;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.12);
        }
    }
}
