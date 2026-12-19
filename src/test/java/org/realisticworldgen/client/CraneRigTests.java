package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CraneRigTests {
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
    @Test void bowDropsBeakAndKeepsFeetDown() {
        var m=new CraneRenderer.Model(CraneRenderer.Model.layer().bakeRoot());
        var s=new CraneRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        float before=edge(1,1,m.body,m.base,m.neck,m.head,m.bill);
        s.bow=1;
        m.setupAnim(s);
        float after=edge(1,1,m.body,m.base,m.neck,m.head,m.bill);
        assertTrue(after-before>12&&after<25,"bow "+before+" "+after);
        assertEquals(24,edge(1,1,m.body,m.leg_r,m.foot_r),.25);
    }
    @Test void flightUnfoldsTipsAndBeatsBothWings() {
        var m=new CraneRenderer.Model(CraneRenderer.Model.layer().bakeRoot());
        var s=new CraneRenderer.State();
        s.spread=1;
        s.ageInTicks=4;
        m.setupAnim(s);
        float up=edge(1,-1,m.body,m.wing_r,m.tip_r);
        assertEquals(-m.wing_r.zRot,m.wing_l.zRot,.01);
        s.ageInTicks=13;
        m.setupAnim(s);
        float down=edge(1,-1,m.body,m.wing_r,m.tip_r);
        assertTrue(up-down>13,"flight "+up+" "+down);
        s.ageInTicks=0;
        m.setupAnim(s);
        float span=edge(0,-1,m.body,m.wing_l,m.tip_l);
        assertTrue(span>12,"span "+span);
        assertTrue(edge(2,1,m.body,m.leg_l,m.foot_l)>10);
    }
    @Test void leapSplaysWingsAndTucksFeet() {
        var m=new CraneRenderer.Model(CraneRenderer.Model.layer().bakeRoot());
        var s=new CraneRenderer.State();
        s.lift=1;
        m.setupAnim(s);
        assertTrue(m.wing_l.zRot>1.5&&m.foot_r.xRot>.72);
        assertTrue(m.leg_r.xRot-m.leg_l.xRot>.48);
    }
}
