package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VulturePeckPoseTests {
    private final VultureRenderer.Model model=new VultureRenderer.Model(VultureRenderer.Model.layer().bakeRoot());
    private final VultureRenderer.State state=new VultureRenderer.State();

    @Test void pecksBetweenPlantedFeetWithoutGoingThroughRock() {
        state.grounded=true;
        for(boolean stained:new boolean[]{false,true}) {
            state.special=stained;
            int dips=0;
            boolean down=false;
            for(int frame=0;frame<80;frame++)for(int step=0;step<=8;step++) {
                state.ageInTicks=frame*.5F;
                state.peck=step/8F;
                model.setupAnim(state);
                float[] low={-100,-100,-100,-100};
                model.body.visit(new PoseStack(),(pose,path,i,cube)->{
                    int part=switch(path) {
                        case "/leg_r/foot_r" -> 0;
                        case "/leg_l/foot_l" -> 1;
                        case "/neck/head/beak/hook" -> 2;
                        default -> 3;
                    };
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                        low[part]=Math.max(low[part],p.y);
                    }
                });
                assertEquals(24,low[0],.025);
                assertEquals(24,low[1],.025);
                assertTrue(low[2]<24&&low[3]<24);
                if(step==0)assertTrue(low[2]<11);
                if(step==8) {
                    if(!down&&low[2]>21)dips++;
                    down=low[2]>21;
                }
            }
            assertEquals(3,dips);
        }
    }

    @Test void takeoffFlightAndBathingWinOverALingeringPeck() {
        for(int mode=0;mode<6;mode++) {
            state.grounded=mode!=0;
            state.spread=mode==1?.3F:0;
            state.lift=mode==2?.4F:0;
            state.release=mode==3?1:0;
            state.bath=mode==4?.6F:0;
            state.walkAnimationSpeed=mode==5?.2F:0;
            state.peck=0;
            model.setupAnim(state);
            var body=model.body.storePose();
            var neck=model.neck.storePose();
            var head=model.head.storePose();
            var foot=model.foot_r.storePose();
            state.peck=1;
            model.setupAnim(state);
            assertEquals(body,model.body.storePose());
            assertEquals(neck,model.neck.storePose());
            assertEquals(head,model.head.storePose());
            assertEquals(foot,model.foot_r.storePose());
        }
    }
}
