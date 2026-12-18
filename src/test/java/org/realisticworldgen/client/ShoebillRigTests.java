package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShoebillRigTests {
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
    @Test void feetStayPlantedAsBillReachesTheWater() {
        var m=new ShoebillRenderer.Model(ShoebillRenderer.Model.layer().bakeRoot());
        var s=new ShoebillRenderer.State();
        s.grounded=true;
        m.setupAnim(s);
        float high=edge(1,1,m.body,m.neck,m.head,m.upper,m.hook);
        s.tilt=1;
        m.setupAnim(s);
        float low=edge(1,1,m.body,m.neck,m.head,m.upper,m.hook);
        assertTrue(low-high>11&&low>21,"bill "+high+" "+low);
        assertEquals(24,edge(1,1,m.body,m.leg_l,m.foot_l),.22);
    }
    @Test void hingedSnapClosesTheJaw() {
        var m=new ShoebillRenderer.Model(ShoebillRenderer.Model.layer().bakeRoot());
        var s=new ShoebillRenderer.State();
        s.gape=1;
        m.setupAnim(s);
        float open=m.lower.xRot-m.upper.xRot;
        s.gape=0;
        m.setupAnim(s);
        assertTrue(open>.4F);
        assertEquals(m.upper.xRot,m.lower.xRot,.001);
    }
    @Test void wingsMoveThroughOppositeHalfStrokes() {
        var m=new ShoebillRenderer.Model(ShoebillRenderer.Model.layer().bakeRoot());
        var s=new ShoebillRenderer.State();
        s.spread=1;
        s.ageInTicks=3;
        m.setupAnim(s);
        float up=edge(1,-1,m.body,m.wing_r,m.tip_r);
        s.ageInTicks=10;
        m.setupAnim(s);
        float down=edge(1,-1,m.body,m.wing_r,m.tip_r);
        assertTrue(up-down>8,"stroke "+up+" "+down);
        assertTrue(edge(0,-1,m.body,m.wing_l,m.tip_l)>12);
        assertTrue(edge(2,1,m.body,m.leg_l,m.foot_l)>12);
    }
}
