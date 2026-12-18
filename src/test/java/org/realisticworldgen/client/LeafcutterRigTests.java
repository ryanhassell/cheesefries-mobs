package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LeafcutterRigTests {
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
    @Test void leafOnlyOnLoadedWorker() {
        var m=new LeafcutterRenderer.Model(LeafcutterRenderer.Model.layer().bakeRoot());
        var s=new LeafcutterRenderer.State();
        m.setupAnim(s);
        assertFalse(m.leaf.visible);
        s.loaded=true;
        m.setupAnim(s);
        assertTrue(m.leaf.visible);
        assertTrue(edge(1,-1,m.body,m.head,m.bite,m.leaf)>-14);
        s.loaded=false;
        m.setupAnim(s);
        assertFalse(m.leaf.visible);
    }
    @Test void oppositeTripodsLiftTogether() {
        var m=new LeafcutterRenderer.Model(LeafcutterRenderer.Model.layer().bakeRoot());
        var s=new LeafcutterRenderer.State();
        s.walkAnimationSpeed=.65F;
        m.setupAnim(s);
        float fore=edge(1,1,m.body,m.front_r,m.hand_r);
        float middle=edge(1,1,m.body,m.mid_l,m.knee_l);
        float back=edge(1,1,m.body,m.back_r,m.foot_r);
        assertTrue(fore<23.64F&&middle<23.64F&&back<23.64F);
        s.walkAnimationPos=(float)Math.PI/4.1F;
        m.setupAnim(s);
        assertTrue(edge(1,1,m.body,m.front_r,m.hand_r)>fore+.3F);
        assertTrue(edge(1,1,m.body,m.mid_l,m.knee_l)>middle+.3F);
        assertTrue(edge(1,1,m.body,m.back_r,m.foot_r)>back+.3F);
    }
    @Test void bladeTiltsAndFootingHoldsDuringCut() {
        var m=new LeafcutterRenderer.Model(LeafcutterRenderer.Model.layer().bakeRoot());
        var s=new LeafcutterRenderer.State();
        s.loaded=true;
        m.setupAnim(s);
        float pitch=m.leaf.xRot;
        for(int i=0;i<=60;i++) {
            s.ageInTicks=i;
            s.snip=i/60F;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.08);
        }
        assertTrue(m.leaf.xRot>pitch+.22F);
    }
}
