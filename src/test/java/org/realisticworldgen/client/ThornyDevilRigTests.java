package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ThornyDevilRigTests {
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
    @Test void rocksOverPlantedFeet() {
        var m=new ThornyDevilRenderer.Model(ThornyDevilRenderer.Model.layer().bakeRoot());
        var s=new ThornyDevilRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        float a=m.body.xRot;
        s.ageInTicks=6;
        m.setupAnim(s);
        assertEquals(24,edge(1,1,m.body),.01);
        assertTrue(Math.abs(a-m.body.xRot)>.07F);
    }
    @Test void channelsReachTheMouth() {
        var m=new ThornyDevilRenderer.Model(ThornyDevilRenderer.Model.layer().bakeRoot());
        var s=new ThornyDevilRenderer.State();
        assertTrue(ThornyDevilRenderer.backZ(0)>3);
        assertEquals(-4.31F,ThornyDevilRenderer.backZ(.62F),.001);
        assertEquals(0,ThornyDevilRenderer.headZ(.62F),.001);
        assertTrue(ThornyDevilRenderer.headZ(1)<-3.9F);
    }
    @Test void bowsToSip() {
        var m=new ThornyDevilRenderer.Model(ThornyDevilRenderer.Model.layer().bakeRoot());
        var s=new ThornyDevilRenderer.State();
        m.setupAnim(s);
        float height=edge(1,-1,m.body,m.tail,m.tip);
        float look=m.head.xRot;
        s.flow=.8F;
        m.setupAnim(s);
        assertTrue(m.head.xRot>look+.21F&&edge(1,-1,m.body,m.tail,m.tip)<height-3);
    }
}
