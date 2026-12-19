package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffinRigTests {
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
    @Test void flightOpensBothTips() {
        var m=new PuffinRenderer.Model(PuffinRenderer.Model.layer().bakeRoot());
        var s=new PuffinRenderer.State();
        s.fly=1;
        m.setupAnim(s);
        float span=edge(0,1,m.body,m.wing_r,m.fan_r)+edge(0,-1,m.body,m.wing_l,m.fan_l);
        assertTrue(span>23,"span "+span);
        assertEquals(-m.wing_r.zRot,m.wing_l.zRot,.01);
        assertEquals(-m.fan_r.zRot,m.fan_l.zRot,.01);
    }
    @Test void beatsUnderwater() {
        var m=new PuffinRenderer.Model(PuffinRenderer.Model.layer().bakeRoot());
        var s=new PuffinRenderer.State();
        s.plunge=s.fly=1;
        s.ageInTicks=2;
        m.setupAnim(s);
        float up=edge(1,-1,m.body,m.wing_r,m.fan_r);
        float tip=m.fan_r.zRot;
        s.ageInTicks=6;
        m.setupAnim(s);
        float down=edge(1,-1,m.body,m.wing_r,m.fan_r);
        assertTrue(up-down>8&&Math.abs(tip-m.fan_r.zRot)>.23,"stroke "+up+" "+down);
    }
    @Test void deliversWithFeetPlanted() {
        var m=new PuffinRenderer.Model(PuffinRenderer.Model.layer().bakeRoot());
        var s=new PuffinRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        float high=edge(1,1,m.body,m.head,m.bill,m.tip);
        s.bow=1;
        m.setupAnim(s);
        float low=edge(1,1,m.body,m.head,m.bill,m.tip);
        assertTrue(low>high+2,"bow "+high+" "+low);
        assertEquals(24,edge(1,1,m.body,m.leg_l,m.foot_l),.12);
    }
}
