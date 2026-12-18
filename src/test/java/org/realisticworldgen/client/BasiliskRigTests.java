package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BasiliskRigTests {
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
    @Test void onAllFoursAtRest() {
        var m=new BasiliskRenderer.Model(BasiliskRenderer.Model.layer().bakeRoot());
        var s=new BasiliskRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        assertEquals(24,edge(1,1,m.body,m.arm_r,m.hand_r),.12);
        assertEquals(24,edge(1,1,m.body,m.leg_l,m.foot_l),.12);
    }
    @Test void alternateSurfaceSteps() {
        var m=new BasiliskRenderer.Model(BasiliskRenderer.Model.layer().bakeRoot());
        var s=new BasiliskRenderer.State();
        s.rear=1;
        s.ageInTicks=1.5F;
        m.setupAnim(s);
        assertTrue(edge(2,1,m.body,m.leg_l,m.foot_l)>6);
        assertTrue(edge(2,1,m.body,m.leg_r,m.foot_r)<4);
        s.ageInTicks=4.5F;
        m.setupAnim(s);
        assertTrue(edge(2,1,m.body,m.leg_r,m.foot_r)>6);
        assertTrue(edge(2,1,m.body,m.leg_l,m.foot_l)<4);
    }
    @Test void chestAndFrontFeetRiseForTheDash() {
        var m=new BasiliskRenderer.Model(BasiliskRenderer.Model.layer().bakeRoot());
        var s=new BasiliskRenderer.State();
        s.rear=1;
        for(int i=0;i<24;i++) {
            s.ageInTicks=i*.25F;
            m.setupAnim(s);
            assertTrue(edge(1,1,m.body,m.arm_l,m.hand_l)<22);
            assertTrue(edge(1,1,m.body,m.arm_r,m.hand_r)<22);
            assertEquals(24,edge(1,1,m.body),.1);
        }
    }
}
