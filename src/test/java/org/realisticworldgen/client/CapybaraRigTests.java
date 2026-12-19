package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CapybaraRigTests {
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
    @Test void paddlesWithAlternatingFeet() {
        var m=new CapybaraRenderer.Model(CapybaraRenderer.Model.layer().bakeRoot());
        var s=new CapybaraRenderer.State();
        s.wet=1;
        s.ageInTicks=4;
        m.setupAnim(s);
        assertTrue(m.near.xRot<m.far.xRot-.45F&&m.hind.xRot<m.haunch.xRot-.45F);
        s.ageInTicks=13;
        m.setupAnim(s);
        assertTrue(m.near.xRot>m.far.xRot+.45F&&m.hind.xRot>m.haunch.xRot+.45F);
    }
    @Test void keepsMuzzleAboveWaterWhileSoaking() {
        var m=new CapybaraRenderer.Model(CapybaraRenderer.Model.layer().bakeRoot());
        var s=new CapybaraRenderer.State();
        s.wet=s.soak=1;
        for(int i=0;i<80;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            assertTrue(edge(1,-1,m.body,m.chest,m.head,m.muzzle)>-13);
            assertTrue(Math.abs(m.near.xRot-m.far.xRot)<.19F);
        }
    }
    @Test void feetStayGrounded() {
        var m=new CapybaraRenderer.Model(CapybaraRenderer.Model.layer().bakeRoot());
        var s=new CapybaraRenderer.State();
        s.grounded=true;
        for(int i=0;i<90;i++) {
            s.walkAnimationSpeed=.82F;
            s.ageInTicks=i;
            s.walkAnimationPos=i*.17F;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.25);
        }
    }
}
