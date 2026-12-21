package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.fauna.GreySeal;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.GreySealRenderState.Pose;
import static org.realisticworldgen.fabric.fauna.GreySeal.Work;

class SealBottlePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void wetRestEasesInAndReleasesFasterForAThreatOrCatch() {
        float lift=0;
        for(int i=1;i<=16;i++) {
            lift=GreySeal.bottleStep(lift,Work.BOTTLE,true);
            assertEquals(i/16F,lift);
        }
        for(var work:new Work[]{Work.FLEE,Work.CATCH,Work.DIVE,Work.SWIM}) {
            float now=lift;
            int ticks=work==Work.SWIM?12:5;
            for(int t=0;t<ticks;t++) {
                float before=now;
                now=GreySeal.bottleStep(now,work,true);
                assertTrue(now<before);
            }
            assertEquals(0,now,.0001);
        }
        assertEquals(0,GreySeal.bottleStep(lift,Work.BOTTLE,false));
        assertEquals(Pose.BOTTLE,GreySealRenderState.poseOf(Work.BOTTLE,false,true));
        assertEquals(Pose.IDLE,GreySealRenderState.poseOf(Work.BOTTLE,false,false));
        assertEquals(Pose.GALUMPH,GreySealRenderState.poseOf(Work.BOTTLE,true,false));
    }

    @Test void bullCowAndPupPivotInsideClearWaterWithTheNoseOutAndBothFeetDown() {
        for(boolean pup:new boolean[]{false,true}) for(boolean bull:new boolean[]{false,true}) {
            if(pup&&bull) continue;
            var model=new GreySealModel((pup?GreySealModel.createPupLayer():GreySealModel.createBodyLayer()).bakeRoot());
            var torso=model.root().getChild("torso");
            var head=torso.getChild("head");
            var frame=new GreySealRenderState();
            frame.isBaby=pup;
            frame.pose=Pose.BOTTLE;
            double size=GreySeal.buildScale(bull,pup);
            double surface=(pup?.22:GreySeal.EYES*size)-RiverOtter.EYE_OUT;
            double floor=-(Blocks.WATER.defaultBlockState().getFluidState().getOwnHeight()+(pup?1:2));
            var stack=new PoseStack();
            var point=new Vector3f();
            for(int age=0;age<80;age++) {
                frame.ageInTicks=age;
                float previous=0;
                for(int step=0;step<=16;step++) {
                    frame.bottle=step/16F;
                    model.setupAnim(frame);
                    assertTrue(Math.abs(torso.xRot-previous)<.14F);
                    previous=torso.xRot;
                    if(step==16) {
                        assertTrue(torso.xRot< -1.34F);
                        assertEquals(-.28F,head.xRot+torso.xRot,.001F);
                    }
                    model.root().visit(stack,(pose,path,index,cube)->{
                        for(var face:cube.polygons) for(var v:face.vertices()) {
                            pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                            double height=(1.501-point.y)*size-surface;
                            assertTrue(height>floor+.025&&height<1,path);
                            assertTrue(Math.hypot(point.x,point.z)*size<(pup?.75:1.35),path);
                            if(frame.bottle==1) {
                                if(path.endsWith("/muzzle")) assertTrue(height>.025,path);
                                if(path.contains("/hf_")) assertTrue(height<(pup?-.35:-.85),path);
                            }
                        }
                    });
                }
            }
        }
    }
}
