package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HatchetfishRigTests {
    private static float edge(int axis,float sign,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] max={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            if(!path.isEmpty())return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                max[0]=Math.max(max[0],sign*p.get(axis));
            }
        });
        return max[0];
    }
    @Test void counterlightFollowsBody() {
        var m=new HatchetfishRenderer.Model(HatchetfishRenderer.Model.layer().bakeRoot());
        var s=new HatchetfishRenderer.State();
        var light=new HatchetfishRenderer.Lamps(HatchetfishRenderer.Lamps.layer().bakeRoot());
        s.phase=1.3F;
        for(int i=0;i<45;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            light.setupAnim(s);
            assertEquals(m.body.xRot,light.body.xRot,.0001);
            assertEquals(m.body.yRot,light.body.yRot,.0001);
            assertEquals(m.body.zRot,light.body.zRot,.0001);
            assertEquals(edge(1,1,m.body),edge(1,1,light.body),.06);
        }
    }
    @Test void counterlightStaysOnTheBellyThroughBothTwilightTurns() {
        var fish=new HatchetfishRenderer.Model(HatchetfishRenderer.Model.layer().bakeRoot());
        var lamps=new HatchetfishRenderer.Lamps(HatchetfishRenderer.Lamps.layer().bakeRoot());
        var s=new HatchetfishRenderer.State();
        for(double lift:new double[]{.028,0,-.028,.5,-.5}) {
            s.pitch=HatchetfishRenderer.pitch(lift);
            assertEquals(Math.signum(lift),Math.signum(s.pitch),0);
            assertTrue(Math.abs(s.pitch)<=16);
            for(int tick=0;tick<60;tick++) {
                s.ageInTicks=tick;
                fish.setupAnim(s);
                lamps.setupAnim(s);
                assertEquals(fish.body.xRot,lamps.body.xRot,.0001);
                if(lift!=0)assertTrue(lift*fish.body.xRot<0,"snout must lead the turn");
                assertEquals(edge(1,1,fish.body),edge(1,1,lamps.body),.06);
                fish.body.visit(new PoseStack(),(pose,path,i,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var point=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
                        assertTrue(Math.hypot(point.x,point.z)<.54);
                        double height=1.5-point.y;
                        assertTrue(height>-.13&&height<.60,"fin outside the water clearance");
                    }
                });
            }
        }
    }
    @Test void forkedTail() {
        var m=new HatchetfishRenderer.Model(HatchetfishRenderer.Model.layer().bakeRoot());
        var s=new HatchetfishRenderer.State();
        s.ageInTicks=5.36F;
        m.setupAnim(s);
        assertTrue(m.fork.yRot>.4&&m.lower.yRot>.4);
        assertTrue(m.fork.xRot>.41&&m.lower.xRot<-.41);
    }
    @Test void risingJaw() {
        var m=new HatchetfishRenderer.Model(HatchetfishRenderer.Model.layer().bakeRoot());
        var s=new HatchetfishRenderer.State();
        m.setupAnim(s);
        assertTrue(m.jaw.xRot<-.34);
        float a=m.jaw.xRot;
        s.ageInTicks=8;
        m.setupAnim(s);
        assertTrue(m.jaw.xRot<a-.04);
    }
}
