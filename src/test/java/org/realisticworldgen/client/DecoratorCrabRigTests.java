package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DecoratorCrabRigTests {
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
    @Test void snipsOnSand() {
        var m=new DecoratorCrabRenderer.Model(DecoratorCrabRenderer.Model.layer().bakeRoot());
        var s=new DecoratorCrabRenderer.State();
        s.step=16;
        m.setupAnim(s);
        float low=edge(1,1,m.shell,m.claw_r,m.pincer_r);
        assertTrue(low>=23&&low<=24.05,"Claw "+low);
    }
    @Test void liftsPastBrow() {
        var m=new DecoratorCrabRenderer.Model(DecoratorCrabRenderer.Model.layer().bakeRoot());
        var s=new DecoratorCrabRenderer.State();
        s.step=48;
        m.setupAnim(s);
        assertTrue(edge(1,-1,m.shell,m.claw_r,m.pincer_r)>edge(1,-1,m.shell,m.face)+2);
    }
    @Test void sideStep() {
        var m=new DecoratorCrabRenderer.Model(DecoratorCrabRenderer.Model.layer().bakeRoot());
        var s=new DecoratorCrabRenderer.State();
        s.walkAnimationPos=.77F;
        s.walkAnimationSpeed=.6F;
        m.setupAnim(s);
        assertTrue(m.upper_r.yRot>.96&&m.mid_r.yRot<-.24);
        assertEquals(24,edge(1,1,m.shell),.01);
    }
}
