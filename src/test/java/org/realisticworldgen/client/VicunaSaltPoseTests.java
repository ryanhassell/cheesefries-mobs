package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VicunaSaltPoseTests {
    @Test void muzzleMeetsEachHeightAndLiftsBetweenLapsWithoutClipping() {
        var model=new VicunaModel(VicunaModel.createBodyLayer().bakeRoot(),false);
        var s=new VicunaRenderState();
        var pose=new PoseStack();
        var p=new Vector3f();
        for(int layer=0;layer<=3;layer++) {
            s.saltLayers=layer;
            float top=layer*.125F;
            float near=2,far=0;
            for(int frame=0;frame<=152;frame++) {
                s.ageInTicks=frame*.5F;
                s.lick=Math.min(1,Math.min(s.ageInTicks/16,(76-s.ageInTicks)/12));
                s.xRot=frame<76?35:-35;
                s.yRot=60;
                model.setupAnim(s);
                float[] gap={2};
                int[] feet={0};
                model.root().visit(pose,(matrix,path,i,cube)->{
                    float bottom=2;
                    boolean leg=path.startsWith("/fore")||path.startsWith("/hind");
                    for(var side:cube.polygons)for(var v:side.vertices()) {
                        matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                        float height=1.5F-p.y,reach=-p.z;
                        bottom=Math.min(bottom,height);
                        assertTrue(height>=-.0001F);
                        if(leg)assertTrue(reach<.42F);
                        if(reach>.42F)assertTrue(height>=top,"pile intersection");
                        if(path.equals("/neck/head")) {
                            gap[0]=Math.min(gap[0],height-top);
                            if(height-top<.01F)assertTrue(reach>.59F&&reach<1.41F&&Math.abs(p.x)<.4F);
                        }
                    }
                    if(leg) {
                        assertEquals(0,bottom,.0001F);
                        feet[0]++;
                    }
                });
                assertEquals(4,feet[0]);
                if(s.lick==1) {
                    near=Math.min(near,gap[0]);
                    far=Math.max(far,gap[0]);
                }
            }
            assertTrue(near>=0&&near<.005F,"closest "+near);
            assertTrue(far-near>.018F,"lift "+(far-near));
        }
    }

    @Test void aLateDipNeverOverridesTheCriaOrAnActivePose() {
        for(boolean cria:new boolean[]{false,true}) {
            var layer=cria?VicunaModel.createCriaLayer():VicunaModel.createBodyLayer();
            var model=new VicunaModel(layer.bakeRoot(),cria);
            var s=new VicunaRenderState();
            s.walkAnimationSpeed=.7F;
            for(var pose:VicunaRenderState.Pose.values()) {
                if(!cria&&pose==VicunaRenderState.Pose.IDLE)continue;
                s.pose=pose;
                s.lick=0;
                model.setupAnim(s);
                float neck=model.neckPart().xRot,head=model.headPart().xRot;
                s.lick=1;
                model.setupAnim(s);
                assertEquals(neck,model.neckPart().xRot,.0001);
                assertEquals(head,model.headPart().xRot,.0001);
            }
        }
    }
}
