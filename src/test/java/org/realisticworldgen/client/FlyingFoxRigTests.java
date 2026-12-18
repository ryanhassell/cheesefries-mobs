package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FlyingFoxRigTests {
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
    @Test void threeJointsPowerTheStroke() {
        var m=new FlyingFoxRenderer.Model(FlyingFoxRenderer.Model.layer().bakeRoot());
        var s=new FlyingFoxRenderer.State();
        s.fly=1;
        float min=2,max=-2,low=2,high=-2,lo=2,hi=-2;
        for(int i=0;i<90;i++) {
            s.ageInTicks=i;m.setupAnim(s);
            min=Math.min(min,m.arm_r.zRot);max=Math.max(max,m.arm_r.zRot);
            low=Math.min(low,m.wing_r.zRot);high=Math.max(high,m.wing_r.zRot);
            lo=Math.min(lo,m.tip_r.zRot);hi=Math.max(hi,m.tip_r.zRot);
            assertEquals(-m.wing_r.zRot,m.wing_l.zRot,.001);
            assertEquals(-m.tip_l.zRot,m.tip_r.zRot,.001);
        }
        assertTrue(max-min>1.4&&high-low>.47&&hi-lo>.60);
    }
    @Test void pairedFeetHangFromTheBranch() {
        var m=new FlyingFoxRenderer.Model(FlyingFoxRenderer.Model.layer().bakeRoot());
        var s=new FlyingFoxRenderer.State();
        s.hang=1;
        for(int i=0;i<100;i++) {
            s.ageInTicks=i;
            s.feed=i/99F;
            m.setupAnim(s);
            assertEquals(Math.PI/2,m.body.xRot,.001);
            assertEquals(9.92F,-edge(1,-1,m.body),.24);
            assertTrue(edge(0,1,m.body,m.arm_r)<6);
        }
    }
    @Test void wingsClearFloorAtRest() {
        var m=new FlyingFoxRenderer.Model(FlyingFoxRenderer.Model.layer().bakeRoot());
        var s=new FlyingFoxRenderer.State();
        s.landed=true;
        for(int i=0;i<120;i++) {
            s.ageInTicks=i;m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.25);
        }
    }
}
