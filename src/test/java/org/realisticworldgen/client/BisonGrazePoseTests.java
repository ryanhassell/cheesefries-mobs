package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Bison;

import static org.junit.jupiter.api.Assertions.*;

class BisonGrazePoseTests {
    @Test void everyMealLowersAndReleasesTheMuzzleWithGroundContact() {
        var stack=new PoseStack();
        var point=new Vector3f();
        for(int form=0;form<3;form++) {
            var s=new BisonRenderState();
            s.isBaby=form==2;
            s.male=form==1;
            s.scale=s.male?(float)Bison.BULL_SCALE:1;
            var root=(s.isBaby?BisonModel.createCalfLayer():BisonModel.createBodyLayer()).bakeRoot();
            var model=new BisonModel(root,s.isBaby);
            var head=model.rig().getChild("head");
            for(float individual:new float[]{0,.41F,1}) {
                s.individual=individual;
                s.work=Bison.Work.GRAZE;
                float low=0,previous=0;
                for(int i=0;i<=220;i++) {
                    float tick=i*.5F;
                    s.ageInTicks=401+tick;
                    s.graze=Math.clamp(Math.min(tick,110-tick)/10,0,1);
                    model.setupAnim(s);
                    if(i>0)assertTrue(Math.abs(head.xRot-previous)<.15F,"abrupt change");
                    previous=head.xRot;
                    float[] bottom={0,0};
                    root.visit(stack,(pose,path,index,cube)->{
                        boolean muzzle=path.endsWith("/muzzle");
                        for(var face:cube.polygons)for(var v:face.vertices()) {
                            pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                            bottom[0]=Math.max(bottom[0],point.y*16);
                            if(muzzle)bottom[1]=Math.max(bottom[1],point.y*16);
                        }
                    });
                    assertEquals(24F,bottom[0],.015F);
                    if(s.graze==0)assertTrue(bottom[1]<22F);
                    low=Math.max(low,bottom[1]);
                }
                assertTrue(low>=23.4F,"no bite within 100 ticks");
                s.work=Bison.Work.IDLE;
                model.setupAnim(s);
                assertEquals(previous,head.xRot,.04F);
            }
        }
    }
}
