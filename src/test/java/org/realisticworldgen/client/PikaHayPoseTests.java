package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PikaHayPoseTests {
    @Test void noseDipsIntoThePileAndLiftsWithoutLosingGroundContact() {
        var model=new PikaRenderer.Model(PikaRenderer.Model.layer().bakeRoot());
        var state=new PikaRenderer.State();
        state.grounded=true;
        var stack=new PoseStack();
        var point=new Vector3f();
        for(int phase=0;phase<4;phase++) {
            float near=1,high=0,left=0,right=0;
            state.phase=phase*1.57F;
            for(int frame=0;frame<=134;frame++) {
                float t=frame*.5F;
                state.ageInTicks=t;
                state.sort=Math.min(1,Math.min(t/8,(67-t)/5));
                model.setupAnim(state);
                float[] low={1,1};
                model.root().visit(stack,(matrix,path,i,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        float gap=1.5F-point.y;
                        assertTrue(gap>=-.0001F);
                        if(path.equals("/body/head"))low[0]=Math.min(low[0],gap);
                        if(path.startsWith("/body/fore")||path.startsWith("/body/hind"))low[1]=Math.min(low[1],gap);
                    }
                });
                assertTrue(low[1]<.001F,"floating paws "+low[1]);
                if(state.sort==1) {
                    near=Math.min(near,low[0]);
                    high=Math.max(high,low[0]);
                    left=Math.min(left,model.head.yRot);
                    right=Math.max(right,model.head.yRot);
                }
            }
            assertTrue(near<.025F&&high-near>.1F,"head clearance "+near+".."+high);
            assertTrue(left<-.24F&&right>.24F);
        }
    }
    @Test void harvestingBoundingAndRunningOverrideAStaleInspection() {
        var m=new PikaRenderer.Model(PikaRenderer.Model.layer().bakeRoot());
        var s=new PikaRenderer.State();
        for(int i=0;i<3;i++) {
            s.grounded=i!=1;
            s.nibble=i==0?1:0;
            s.walkAnimationSpeed=i==2?1:0;
            s.sort=0;m.setupAnim(s);
            float pitch=m.head.xRot,yaw=m.head.yRot,ear=m.ear_l.zRot;
            s.sort=1;m.setupAnim(s);
            assertEquals(pitch,m.head.xRot,.0001F);
            assertEquals(yaw,m.head.yRot,.0001F);
            assertEquals(ear,m.ear_l.zRot,.0001F);
        }
    }
}
