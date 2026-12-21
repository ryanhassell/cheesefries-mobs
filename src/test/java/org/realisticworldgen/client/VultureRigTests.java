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
    @Test void returnToTheStonePlantsTheClawsBeforeTheWingsFold() {
        var m=new VultureRenderer.Model(VultureRenderer.Model.layer().bakeRoot());
        var s=new VultureRenderer.State();
        s.grounded=true;
        // RETURN has just become PECK. Lift fades by .16 per tick even on the stone.
        float old=1;
        for(int tick=0;tick<7;tick++) {
            float next=Math.max(0,old-.16F);
            for(int i=0;i<4;i++) {
                s.lift=old+(next-old)*(i*.25F);
                s.ageInTicks=80+tick+i*.25F;
                m.setupAnim(s);
                assertEquals(24,edge(1,1,m.body,m.leg_r,m.foot_r),.001F);
                assertEquals(24,edge(1,1,m.body,m.leg_l,m.foot_l),.001F);
            }
            old=next;
        }
    }

    @Test void escapeDownstrokeClearsTheRockWithoutFreezing() {
        var m=new VultureRenderer.Model(VultureRenderer.Model.layer().bakeRoot());
        var s=new VultureRenderer.State();
        s.grounded=true;
        float min=100,max=-100;
        for(int phase=0;phase<32;phase++) {
            s.phase=phase*net.minecraft.util.Mth.TWO_PI/32;
            for(int frame=0;frame<=25;frame++) {
                s.spread=Math.max(0,1-frame*.04F);
                s.ageInTicks=80+frame*.25F;
                m.setupAnim(s);
                float low=edge(1,1,m.body,m.wing_r);
                assertTrue(low<24&&edge(1,1,m.body,m.wing_l)<24,"wing through rock at spread "+s.spread);
                if(frame==0) {
                    min=Math.min(min,low);
                    max=Math.max(max,low);
                }
            }
        }
        assertTrue(max-min>6,"keep a visible braking stroke");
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
