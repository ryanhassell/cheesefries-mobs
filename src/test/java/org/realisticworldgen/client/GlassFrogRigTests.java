package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GlassFrogRigTests {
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
    @Test void springExtendsFoldedFeet() {
        var m=new GlassFrogRenderer.Model(GlassFrogRenderer.Model.layer().bakeRoot());
        var s=new GlassFrogRenderer.State();
        m.setupAnim(s);
        float rest=edge(2,1,m.body,m.hind_l,m.toe_l);
        s.spring=1;
        m.setupAnim(s);
        float leap=edge(2,1,m.body,m.hind_l,m.toe_l);
        assertTrue(leap-rest>2,"leap "+leap+" "+rest);
        assertTrue(m.hind_l.xRot>2&&m.toe_l.xRot<-2);
    }
    @Test void turnsToHoldLeaf() {
        var m=new GlassFrogRenderer.Model(GlassFrogRenderer.Model.layer().bakeRoot());
        var s=new GlassFrogRenderer.State();
        s.guard=1;
        m.setupAnim(s);
        assertEquals(-Math.PI,m.body.zRot,.01);
        assertEquals(-m.arm_r.zRot,m.arm_l.zRot,.01);
        assertTrue(edge(1,-1,m.body)>-21);
    }
    @Test void crouchTouchesGround() {
        var m=new GlassFrogRenderer.Model(GlassFrogRenderer.Model.layer().bakeRoot());
        var s=new GlassFrogRenderer.State();
        s.grounded=true;
        for(int i=0;i<55;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.25);
        }
    }
}
