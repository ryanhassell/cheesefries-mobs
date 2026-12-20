package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VultureBathPoseTests {
    @Test void bothFeetStayDownThroughTheCrouchAndWingsAlternateAboveTheRock() {
        var model=new VultureRenderer.Model(VultureRenderer.Model.layer().bakeRoot());
        var s=new VultureRenderer.State();
        var stack=new PoseStack();
        s.grounded=true;
        float minShake=1,maxShake=-1;
        for(int tick=0;tick<100;tick++)for(int step=0;step<=8;step++) {
            s.ageInTicks=tick;
            s.bath=step/8F;
            model.setupAnim(s);
            float[] low={-100,-100,-100,-100,-100};
            model.body.visit(stack,(pose,path,i,cube)->{
                int part=switch(path) {
                    case "/leg_r/foot_r" -> 0;
                    case "/leg_l/foot_l" -> 1;
                    case "" -> 2;
                    case "/neck/head/beak/hook" -> 3;
                    default -> 4;
                };
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                    low[part]=Math.max(low[part],p.y);
                    // Leave a fifth of a block for an imperfect stop inside the cleared four-by-three area.
                    assertTrue(Math.abs(p.x)<20.8F&&p.z<20.8F&&p.z>-36.8F);
                    assertTrue(p.y<=24.001F);
                }
            });
            assertEquals(24,low[0],.025);
            assertEquals(24,low[1],.025);
            if(step==8) {
                assertTrue(low[2]>23&&low[3]>18&&low[3]<23);
                float shake=model.wing_r.zRot+model.wing_l.zRot;
                minShake=Math.min(minShake,shake);
                maxShake=Math.max(maxShake,shake);
            }
        }
        assertTrue(minShake<-.3F&&maxShake>.3F);
    }

    @Test void aTakeoffIgnoresTheLastBathFrame() {
        var model=new VultureRenderer.Model(VultureRenderer.Model.layer().bakeRoot());
        var s=new VultureRenderer.State();
        s.lift=1;
        s.ageInTicks=7;
        model.setupAnim(s);
        var body=model.body.storePose();
        var wing=model.wing_r.storePose();
        var foot=model.foot_l.storePose();
        s.bath=1;
        model.setupAnim(s);
        assertEquals(body,model.body.storePose());
        assertEquals(wing,model.wing_r.storePose());
        assertEquals(foot,model.foot_l.storePose());
    }
}
