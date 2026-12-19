package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KangarooRigTests {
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
    private final KangarooRenderer.Model m=new KangarooRenderer.Model(KangarooRenderer.Model.layer().bakeRoot());
    private final KangarooRenderer.State s=new KangarooRenderer.State();
    @Test void tripodAndJump() {
        s.grounded=true;
        m.setupAnim(s);
        assertEquals(24,edge(1,1,m.body,m.tail,m.tip),.06);
        assertEquals(24,edge(1,1,m.body,m.thigh_l,m.shin_l,m.foot_l),.06);
        s.fast=true;
        s.grounded=false;
        s.hop=1;
        m.setupAnim(s);
        assertEquals(0,m.body.xRot+m.tail.xRot+m.tip.xRot,.001);
        assertEquals(m.thigh_r.xRot,m.thigh_l.xRot,.001);
        assertEquals(m.foot_l.xRot,m.foot_r.xRot,.001);
    }
    @Test void joeyShowsOnlyItsHeadAndResets() {
        s.isBaby=true;
        s.pouched=true;
        m.setupAnim(s);
        assertTrue(m.head.visible&&m.body.skipDraw&&m.chest.skipDraw);
        assertFalse(m.tail.visible||m.arm_l.visible||m.arm_r.visible||m.thigh_l.visible||m.thigh_r.visible);
        s.pouched=false;
        s.isBaby=false;
        m.setupAnim(s);
        assertTrue(m.tail.visible&&m.arm_l.visible&&m.thigh_r.visible&&!m.chest.skipDraw&&!m.body.skipDraw);
        assertEquals(1,m.head.xScale);
    }
    @Test void grazingRestAndKick() {
        s.grounded=true;
        s.graze=1;
        m.setupAnim(s);
        float forage=edge(1,1,m.body,m.chest,m.head,m.muzzle);
        assertTrue(forage>22&&forage<24.01,"grazing "+forage);
        s.graze=0;
        s.rest=1;
        m.setupAnim(s);
        assertTrue(m.body.zRot>1.35);
        assertEquals(24,edge(1,1,m.body),.02);
        s.rest=0;
        s.brace=1;
        m.setupAnim(s);
        float start=edge(2,-1,m.body,m.thigh_r,m.shin_r,m.foot_r);
        s.kick=1;
        m.setupAnim(s);
        float end=edge(2,-1,m.body,m.thigh_r,m.shin_r,m.foot_r);
        assertTrue(end>start+4,"kick "+start+" to "+end);
    }
}
