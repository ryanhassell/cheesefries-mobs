package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class YakRigTests {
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
    private final YakRenderer.Model m=new YakRenderer.Model(YakRenderer.Model.layer().bakeRoot());
    private final YakRenderer.State s=new YakRenderer.State();
    @Test void growthAndEquipmentResetOnSharedModel() {
        s.packed=true;
        m.setupAnim(s);
        assertTrue(m.pad.visible&&m.bag_l.visible&&m.bag_r.visible&&m.fringe_l.visible&&m.fringe_r.visible);
        s.isBaby=true;
        m.setupAnim(s);
        assertFalse(m.base_l.visible||m.base_r.visible||m.bag_l.visible||m.bag_r.visible||m.pad.visible||m.fringe_l.visible);
        assertTrue(m.head.xScale>1);
        s.isBaby=false;
        s.shorn=true;
        s.packed=false;
        m.setupAnim(s);
        assertTrue(m.base_r.visible&&m.base_l.visible);
        assertEquals(1,m.head.xScale);
        assertFalse(m.fringe_l.visible||m.fringe_r.visible||m.pad.visible);
    }
    @Test void grazingAndHuddling() {
        s.grounded=true;
        m.setupAnim(s);
        float height=edge(1,1,m.body,m.head,m.muzzle);
        assertTrue(edge(0,1,m.body,m.head,m.base_r)>11);
        assertTrue(edge(1,-1,m.body,m.head,m.base_r,m.tip_r)>edge(1,-1,m.body,m.head,m.muzzle));
        s.close=1;
        m.setupAnim(s);
        assertTrue(m.head.yRot>.22);
        s.close=0;
        s.graze=1;
        m.setupAnim(s);
        float forage=edge(1,1,m.body,m.head,m.muzzle);
        assertTrue(forage>height+3&&forage>22&&forage<=24.01,"muzzle "+height+" -> "+forage);
    }
    @Test void foldedLegsSupportRestingWeight() {
        s.grounded=true;
        s.rest=1;
        m.setupAnim(s);
        float floor=Math.max(edge(1,1,m.body,m.near),edge(1,1,m.body,m.rump,m.hind));
        assertTrue(floor>23.25&&floor<=24.01,"feet "+floor);
        assertTrue(m.body.y>14);
    }
    @Test void strideAndShake() {
        s.grounded=true;
        s.walkAnimationSpeed=.8F;
        for(int i=0;i<120;i++) {
            s.walkAnimationPos=i*.17F;
            s.ageInTicks=i;
            s.shake=i>90?1:0;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.025);
            assertEquals(-m.near.xRot,m.far.xRot,.001);
            assertEquals(-m.hind.xRot,m.haunch.xRot,.001);
        }
        assertNotEquals(0,m.head.zRot);
    }
}
