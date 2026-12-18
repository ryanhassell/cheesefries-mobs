package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SnapperRigTests {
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
    @Test void lureIsHiddenWhenJawsClose() {
        var m=new SnapperRenderer.Model(SnapperRenderer.Model.layer().bakeRoot());
        var s=new SnapperRenderer.State();
        s.open=1;
        m.setupAnim(s);
        assertTrue(m.lure.visible);
        assertTrue(m.jaw.xRot>.64F);
        s.open=0;
        m.setupAnim(s);
        assertFalse(m.lure.visible);
        assertTrue(m.jaw.xRot<.08F);
    }
    @Test void anchoredWormBendsAtTheTip() {
        var m=new SnapperRenderer.Model(SnapperRenderer.Model.layer().bakeRoot());
        var s=new SnapperRenderer.State();
        s.open=1;
        s.ageInTicks=2;
        m.setupAnim(s);
        float still=m.body.y;
        float tip=m.worm.zRot,stem=m.lure.zRot;
        s.ageInTicks=6;
        m.setupAnim(s);
        assertTrue(Math.abs(tip-m.worm.zRot)>.43F&&Math.abs(stem-m.lure.zRot)>.53F);
        assertEquals(still,m.body.y,.001);
    }
    @Test void diagonalsPaddleTogether() {
        var m=new SnapperRenderer.Model(SnapperRenderer.Model.layer().bakeRoot());
        var s=new SnapperRenderer.State();
        s.swim=1;
        s.ageInTicks=8;
        m.setupAnim(s);
        assertTrue(m.arm_r.xRot<m.arm_l.xRot&&m.leg_r.xRot>m.leg_l.xRot);
        assertTrue(m.tail.yRot>.28F);
    }
}
