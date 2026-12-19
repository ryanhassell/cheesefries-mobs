package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TapirRigTests {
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
    @Test void whiteStockingsAreOnTheLeft() {
        var m=new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot());
        var s=new TapirRenderer.State();
        m.setupAnim(s);
        assertTrue(m.hind.x>0&&m.far.x>0);
        assertTrue(m.haunch.x<0&&m.near.x<0);
        assertTrue(org.realisticworldgen.fabric.fauna.RareCoat.present(new java.util.UUID(564,1000)));
        assertFalse(org.realisticworldgen.fabric.fauna.RareCoat.present(new java.util.UUID(564,1001)));
    }
    @Test void walksOnBedThenLiftsNose() {
        var m=new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot());
        var s=new TapirRenderer.State();
        s.wet=s.ford=1;
        s.ageInTicks=4;
        m.setupAnim(s);
        assertTrue(m.near.xRot<-.3F&&m.haunch.xRot>.27F);
        float lower=edge(1,-1,m.body,m.neck,m.head,m.bridge,m.lip);
        s.ford=0;
        m.setupAnim(s);
        assertTrue(edge(1,-1,m.body,m.neck,m.head,m.bridge,m.lip)>lower+3);
        assertTrue(m.lip.xRot<-.26F);
    }
    @Test void feetStayGrounded() {
        var m=new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot());
        var s=new TapirRenderer.State();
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
