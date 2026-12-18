package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JaguarRigTests {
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
    @Test void coiledCatDropsShouldersBeforeDiving() {
        var m=new JaguarRenderer.Model(JaguarRenderer.Model.layer().bakeRoot());
        var s=new JaguarRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        float high=edge(1,-1,m.body,m.neck,m.head);
        s.crouch=1;m.setupAnim(s);
        assertTrue(edge(1,-1,m.body,m.neck,m.head)<high-.65F);
        assertEquals(24,edge(1,1,m.body),.08);
    }
    @Test void diveReachesForwardAndSwimAlternatesPaws() {
        var m=new JaguarRenderer.Model(JaguarRenderer.Model.layer().bakeRoot());
        var s=new JaguarRenderer.State();
        s.stretch=1;
        m.setupAnim(s);
        assertTrue(edge(2,-1,m.body,m.fore_r)>12);
        assertTrue(m.body.xRot>.28F);
        s.paddle=1;
        s.stretch=0;
        s.ageInTicks=3;
        m.setupAnim(s);
        assertTrue(m.fore_r.xRot<m.fore_l.xRot-.87F);
        s.ageInTicks=9;
        m.setupAnim(s);
        assertTrue(m.fore_l.xRot<m.fore_r.xRot-.87F);
    }
    @Test void restingAndWalkingPawsMeetTheGround() {
        var m=new JaguarRenderer.Model(JaguarRenderer.Model.layer().bakeRoot());
        var s=new JaguarRenderer.State();
        s.grounded=true;
        for(int i=0;i<100;i++) {
            s.ageInTicks=i;
            s.walkAnimationSpeed=.75F;
            s.walkAnimationPos=.12F*i;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.08);
        }
    }
}
