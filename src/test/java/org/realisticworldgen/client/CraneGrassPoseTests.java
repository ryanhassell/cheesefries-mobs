package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CraneGrassPoseTests {
    private static PoseStack bill(CraneRenderer.Model m) {
        var p=new PoseStack();
        for(var part:new ModelPart[]{m.body,m.base,m.neck,m.head,m.bill})part.translateAndRotate(p);
        return p;
    }

    @Test void tipFindsTheSampledColumnAndTuftClearsTheGround() {
        var m=new CraneRenderer.Model(CraneRenderer.Model.layer().bakeRoot());
        var s=new CraneRenderer.State();
        s.grounded=true;
        s.bow=s.dip=1;
        var grip=CraneRenderer.Model.TUFT;
        for(int i=0;i<80;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            var p=bill(m);
            var tip=p.last().pose().transformPosition(new Vector3f(0,0,-6.54F/16));
            assertEquals(1,-tip.z,.025);
            assertEquals(.05,1.5-tip.y,.03);
            p.translate(0,0,grip.z()/16);
            grip.turn().accept(p);
            float r=grip.size()/2;
            for(float x:new float[]{-r,r})for(float y:new float[]{-r,r})for(float z:new float[]{-.01F,.01F})
                assertTrue(p.last().pose().transformPosition(new Vector3f(x,y,z)).y<1.5F);
        }
    }

    @Test void releaseReturnsToTheNormalBowAndNeverChangesFlight() {
        var m=new CraneRenderer.Model(CraneRenderer.Model.layer().bakeRoot());
        var s=new CraneRenderer.State();
        s.grounded=true;
        s.dip=1;
        float high=0;
        for(float bow:new float[]{1,.64F,.28F,0}) {
            s.bow=bow;
            m.setupAnim(s);
            var grip=bill(m).last().pose().transformPosition(new Vector3f(0,0,CraneRenderer.Model.TUFT.z()/16));
            assertTrue(1.5F-grip.y>high);
            high=1.5F-grip.y;
        }
        assertEquals(1.38F,high,.03);
        s.grounded=false;
        s.spread=s.bow=1;
        m.setupAnim(s);
        var before=bill(m).last().pose();
        s.dip=0;
        m.setupAnim(s);
        assertEquals(before,bill(m).last().pose());
    }
}
