package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Bison.Work;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BisonSleepTransitionTests {
    @Test void firstAndLastFramesMatchTheAuthoredPosesEvenWhenWakingIntoMotion() {
        for(boolean calf:new boolean[]{false,true}) {
            var model=new BisonModel((calf?BisonModel.createCalfLayer():BisonModel.createBodyLayer()).bakeRoot(),calf);
            var s=new BisonRenderState();
            s.isBaby=calf;
            s.ageInTicks=123.5F;
            s.walkAnimationPos=2.5F;
            s.walkAnimationSpeed=.6F;
            var standing=pose(model,s);
            s.work=Work.SLEEP;
            var sleeping=pose(model,s);
            s.recline=0;
            assertEquals(standing,pose(model,s));
            s.recline=1;
            assertEquals(sleeping,pose(model,s));
            s.work=Work.GALLOP;
            assertEquals(sleeping,pose(model,s));
            s.recline=0;
            var awake=pose(model,s);
            assertNotEquals(standing,awake);
            s.recline=-1;
            assertEquals(awake,pose(model,s));
        }
    }

    @Test void foldingAndRisingKeepTheBackContinuousAndFeetSupported() {
        for(boolean calf:new boolean[]{false,true}) {
            var model=new BisonModel((calf?BisonModel.createCalfLayer():BisonModel.createBodyLayer()).bakeRoot(),calf);
            var s=new BisonRenderState();
            s.isBaby=calf;
            float start=model.rig().y,last=start;
            var p=new Vector3f();
            for(int i=0;i<=90;i++) {
                s.work=i<=60?Work.SLEEP:Work.IDLE;
                s.recline=i<=60?i/60F:(90-i)/30F;
                s.ageInTicks=100+i/3F;
                model.setupAnim(s);
                float y=model.rig().y;
                // Less than one authored texel in a frame at 60 fps, including wake-up.
                assertTrue(Math.abs(y-last)<1F,"jump at frame "+i);
                if(i==60)assertEquals(calf?7.3F:8.8F,y-start,.001F);
                last=y;
                float[] bottom={0};
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    for(var side:cube.polygons)for(var v:side.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                        bottom[0]=Math.max(bottom[0],16*p.y);
                    }
                });
                assertEquals(24F,bottom[0],.015F);
            }
            assertEquals(start,last);
        }
    }

    private static List<PartPose> pose(BisonModel model,BisonRenderState s) {
        model.setupAnim(s);
        return model.root().getAllParts().stream().map(ModelPart::storePose).toList();
    }
}
