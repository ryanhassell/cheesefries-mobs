package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HornbillRigTests {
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
    @Test void opensOnlyTheLowerBillAtTheSeal() {
        var m=new HornbillRenderer.Model(HornbillRenderer.Model.layer().bakeRoot());
        var s=new HornbillRenderer.State();
        s.fly=1;
        m.setupAnim(s);
        float top=m.upper.xRot,lower=m.lower.xRot;
        s.carrying=true;
        s.offer=1;
        m.setupAnim(s);
        assertEquals(top,m.upper.xRot,.001);
        assertTrue(m.lower.xRot>lower+.33F);
        assertTrue(edge(2,-1,m.body,m.neck,m.head,m.upper)>17);
    }
    @Test void primariesTrailBothPowerStrokes() {
        var m=new HornbillRenderer.Model(HornbillRenderer.Model.layer().bakeRoot());
        var s=new HornbillRenderer.State();
        s.fly=1;
        float min=100,max=-100;
        for(int i=0;i<55;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            assertEquals(-m.wing_r.zRot,m.wing_l.zRot,.001);
            assertEquals(-m.tip_r.zRot,m.tip_l.zRot,.001);
            assertTrue(edge(0,1,m.body,m.wing_r)>10);
            min=Math.min(min,m.wing_r.zRot);
            max=Math.max(max,m.wing_r.zRot);
        }
        assertTrue(max-min>1.59F);
    }
    @Test void feetBelowFoldedPrimaries() {
        var m=new HornbillRenderer.Model(HornbillRenderer.Model.layer().bakeRoot());
        var s=new HornbillRenderer.State();
        s.landed=true;
        for(int i=0;i<100;i++) {
            s.ageInTicks=i;
            s.walkAnimationSpeed=.6F;
            s.walkAnimationPos=i*.13F;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.1);
            assertTrue(edge(1,1,m.body,m.wing_l,m.tip_l)<23);
            assertTrue(edge(1,1,m.body,m.wing_r,m.tip_r)<23);
        }
    }
}
