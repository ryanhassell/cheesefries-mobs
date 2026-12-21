package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BearCubBawlTests {
    @Test void aCubRaisesItsMuzzleAndFoldsItsEarsWithoutBreakingStride() {
        for(boolean black:new boolean[]{false,true})for(float speed:new float[]{0,.6F,1}) {
            var root=BrownBearModel.createCubLayer(black).bakeRoot();
            var model=new BrownBearModel(root,true);
            var body=root.getChild("body");
            var head=body.getChild("head");
            var ear=head.getChild("earL");
            var s=new BrownBearRenderState();
            s.black=black;s.isBaby=true;s.walkAnimationSpeed=speed;
            for(int i=0;i<=40;i++) {
                s.ageInTicks=i*.25F;s.walkAnimationPos=i*.23F;
                s.bawl=0;
                model.setupAnim(s);
                float before=nose(root),left=ear.zRot;
                float[] feet=new float[4];
                for(int j=0;j<4;j++)feet[j]=body.getChild("leg"+j).xRot;
                s.bawl=i/40F;
                model.setupAnim(s);
                if(i==0||i==40)assertEquals(before,nose(root),.001F);
                if(i==16) {
                    assertTrue(before-nose(root)>2,"muzzle raised");
                    assertTrue(left-ear.zRot>.45F,"ear folded");
                }
                for(int j=0;j<4;j++)assertEquals(feet[j],body.getChild("leg"+j).xRot,.001F);
            }
        }
    }

    private static float nose(net.minecraft.client.model.geom.ModelPart root) {
        var pose=new PoseStack();
        var part=root.getChild("body");
        part.translateAndRotate(pose);
        for(String name:new String[]{"head","snout"}) {
            part=part.getChild(name);
            part.translateAndRotate(pose);
        }
        return pose.last().pose().transformPosition(0,0,-3.75F/16,new Vector3f()).y*16;
    }

    @Test void staleHurtCannotLiftASleepingCarriedOrBusyCubOrAnAdult() {
        for(int mode=0;mode<6;mode++) {
            var root=mode==0?BrownBearModel.createBodyLayer(false).bakeRoot():BrownBearModel.createCubLayer(false).bakeRoot();
            var model=new BrownBearModel(root,mode!=0);
            var s=new BrownBearRenderState();
            s.isBaby=mode!=0;s.sleep=mode==1?1:0;s.rest=mode==2?1:0;
            s.onShoulder=mode==3;s.eatingComb=mode==4;s.climbing=mode==5;
            model.setupAnim(s);
            float before=nose(root);
            s.bawl=.4F;
            model.setupAnim(s);
            assertEquals(before,nose(root),.001F);
        }
    }
}
