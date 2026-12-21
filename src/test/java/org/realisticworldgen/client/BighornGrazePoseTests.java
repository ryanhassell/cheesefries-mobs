package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.CliffGrazer;
import org.realisticworldgen.fabric.fauna.Bighorn;

import static org.junit.jupiter.api.Assertions.*;

class BighornGrazePoseTests {
    @Test void adultsAndLambsReachTheTuftThreeTimesWithoutBuryingFeetOrHorns() {
        var model=new BighornRenderer.Model(BighornRenderer.Model.layer().bakeRoot());
        var poses=new PoseStack();
        var s=new BighornRenderer.State();
        for(int form=0;form<3;form++) {
            s.ram=form==1;
            s.isBaby=form==2;
            float last=0;
            int pulls=0;
            for(int i=0;i<=Bighorn.CROP_TICKS*8;i++) {
                float t=i/8F;
                s.crop=t;
                s.walkAnimationSpeed=Math.max(0,.18F-t*.025F);
                s.walkAnimationPos=2;
                s.ageInTicks=33+t;
                model.setupAnim(s);
                float[] bottom={-100,-100,-100,-100,-100};
                float[] reach={Float.MAX_VALUE,Float.MIN_VALUE};
                model.body.visit(poses,(pose,path,index,cube)->{
                    int part=switch(path) {
                        case "/front_l" -> 0;
                        case "/front_r" -> 1;
                        case "/back_l" -> 2;
                        case "/back_r" -> 3;
                        case "/neck/head/muzzle" -> 4;
                        default -> -1;
                    };
                    for(var side:cube.polygons)for(var v:side.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                        assertTrue(p.y<=24.001F,path);
                        if(part>=0)bottom[part]=Math.max(bottom[part],p.y);
                        if(part==4) {
                            reach[0]=Math.min(reach[0],-p.z);
                            reach[1]=Math.max(reach[1],-p.z);
                        }
                    }
                });
                for(int foot=0;foot<4;foot++)assertEquals(24,bottom[foot],.001);
                if(i>0)assertTrue(Math.abs(bottom[4]-last)<.4F);
                if(t>=11&&t<=35&&(t-11)%8==0) {
                    assertTrue(bottom[4]>21&&bottom[4]<23.9F,"tip "+bottom[4]);
                    assertTrue(reach[0]<.84*16&&reach[1]>.84*16,"reach "+reach[0]+".."+reach[1]);
                }
                if(t>=15&&t<=31&&(t-15)%8==0) {
                    assertTrue(bottom[4]<21.6F,"pull "+bottom[4]);
                    pulls++;
                }
                last=bottom[4];
            }
            assertEquals(3,pulls);
            assertTrue(last<14);
        }
    }

    @Test void oldCropTimeCannotOverrideWalkSaltClimbOrHornContest() {
        var model=new BighornRenderer.Model(BighornRenderer.Model.layer().bakeRoot());
        var s=new BighornRenderer.State();
        s.walkAnimationPos=2;
        s.walkAnimationSpeed=.4F;
        for(var work:CliffGrazer.Work.values()) {
            s.work=work;
            s.lick=work==CliffGrazer.Work.LICK?1:0;
            s.rear=work==CliffGrazer.Work.REAR?1:0;
            s.struck=work==CliffGrazer.Work.STRUCK?1:0;
            s.crop=-1;
            model.setupAnim(s);
            var normal=model.root().getAllParts().stream().map(p->p.storePose()).toList();
            s.crop=work==CliffGrazer.Work.STAND?Bighorn.CROP_TICKS:13;
            model.setupAnim(s);
            assertEquals(normal,model.root().getAllParts().stream().map(p->p.storePose()).toList());
        }
    }
}
