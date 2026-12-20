package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KomodoBaskPoseTests {
    private final KomodoRenderer.Model model=new KomodoRenderer.Model(KomodoRenderer.Model.layer().bakeRoot());
    private final KomodoRenderer.State state=new KomodoRenderer.State();

    @Test void theBellySettlesAndTheClawsStayPlanted() {
        state.grounded=true;
        var point=new Vector3f();
        var stack=new PoseStack();
        for(int phase:new int[]{0,16,47})for(int yaw:new int[]{-32,0,32}) {
            state.yRot=yaw;
            state.ageInTicks=phase;
            float previous=1;
            for(int blend=0;blend<=20;blend++) {
                state.bask=blend*.05F;
                model.setupAnim(state);
                float[] edge={2,2,2,2,2,2,2};
                model.root().visit(stack,(pose,path,i,cube)->{
                    int part=switch(path) {
                        case "/body" -> 0;
                        case "/body/tail/mid/tip" -> 1;
                        case "/body/neck/head/jaw" -> 2;
                        case "/body/arm_l/foot_l/claws" -> 3;
                        case "/body/arm_r/foot_r/claws" -> 4;
                        case "/body/thigh_l/paw_l/claws" -> 5;
                        case "/body/thigh_r/paw_r/claws" -> 6;
                        default -> -1;
                    };
                    if(part<0)return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        edge[part]=Math.min(edge[part],1.5F-point.y);
                        if(part>=3) {
                            assertTrue(Math.hypot(point.x,point.z)<.96);
                            assertTrue(Math.max(Math.abs(point.x),Math.abs(point.z))<.8);
                        }
                    }
                });
                for(int foot=3;foot<=6;foot++)assertEquals(0,edge[foot],.001);
                assertTrue(edge[0]<previous&&edge[0]>.03F);
                assertTrue(edge[1]>.005F&&edge[2]>.15F);
                if(blend==0)assertTrue(edge[0]>.18F);
                else assertTrue(previous-edge[0]<.01F);
                previous=edge[0];
            }
            assertTrue(previous<.06F);
        }
    }

    @Test void combatMovementAndFloatingOverrideThePose() {
        for(int mode=0;mode<5;mode++) {
            state.grounded=mode!=0;
            state.gape=mode==1?1:0;
            state.snap=mode==2?1:0;
            state.trail=mode==3?1:0;
            state.walkAnimationSpeed=mode==4?1:0;
            state.bask=0;
            model.setupAnim(state);
            float leg=model.arm_l.zRot,neck=model.neck.xRot,tail=model.mid.yRot;
            state.bask=1;
            model.setupAnim(state);
            assertEquals(leg,model.arm_l.zRot);
            assertEquals(neck,model.neck.xRot);
            assertEquals(tail,model.mid.yRot);
            if(mode==1)assertTrue(model.jaw.xRot>.46F&&!model.tongue.visible);
        }
    }
}
