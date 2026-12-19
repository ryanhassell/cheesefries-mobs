package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VultureRigTests {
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
    @Test void unfoldsBothWings() {
        var m=new VultureRenderer.Model(VultureRenderer.Model.layer().bakeRoot());
        var s=new VultureRenderer.State();
        s.lift=1;
        s.ageInTicks=17.17F;
        m.setupAnim(s);
        float width=edge(0,1,m.body,m.wing_r,m.tip_r)+edge(0,-1,m.body,m.wing_l,m.tip_l);
        assertTrue(width>40,"span "+width);
        assertEquals(-m.wing_r.zRot,m.wing_l.zRot,.01);
        assertEquals(2.27,m.tip_r.z,.03);
    }
    @Test void primariesLagTheStroke() {
        var m=new VultureRenderer.Model(VultureRenderer.Model.layer().bakeRoot());
        var s=new VultureRenderer.State();
        s.spread=1;
        s.ageInTicks=4;
        m.setupAnim(s);
        float up=edge(1,-1,m.body,m.wing_r,m.tip_r);
        float tip=m.tip_r.zRot;
        s.ageInTicks=13;
        m.setupAnim(s);
        float down=edge(1,-1,m.body,m.wing_r,m.tip_r);
        assertTrue(up-down>12&&Math.abs(tip-m.tip_r.zRot)>.15,"stroke "+up+" "+down);
    }
    @Test void releasesFromBothFeet() {
        var m=new VultureRenderer.Model(VultureRenderer.Model.layer().bakeRoot());
        var s=new VultureRenderer.State();
        s.lift=1;
        m.setupAnim(s);
        float up=edge(1,1,m.body,m.leg_r,m.foot_r);
        s.release=1;
        m.setupAnim(s);
        float low=edge(1,1,m.body,m.leg_r,m.foot_r);
        assertTrue(low>up+3,"feet "+up+" "+low);
        assertEquals(m.foot_r.xRot,m.foot_l.xRot,.01);
    }
}
