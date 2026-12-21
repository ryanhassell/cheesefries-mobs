package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CrayfishRakePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Vector3f tip(ModelPart body,ModelPart hand,float x) {
        var pose=new PoseStack();
        body.translateAndRotate(pose);
        hand.translateAndRotate(pose);
        hand.getChild("finger").translateAndRotate(pose);
        return pose.last().pose().transformPosition(x/16,.5F/16,-3F/16,new Vector3f()).mul(16);
    }

    @Test void alternatingContactsOnTheBakedModel() {
        var root=CrayfishModel.createBodyLayer().bakeRoot();
        var model=new CrayfishModel(root);
        var trunk=root.getChild("body");
        var st=new CrayfishRenderState();
        st.inWater=true;
        float deepest=0,shallowest=26;
        for(int i=0;i<16;i++) {
            st.individual=i/16F;
            for(int t=1;t<=160;t++) {
                st.ageInTicks=i*321+t*.25F;
                st.rakeTicks=t*.25F;
                st.forage=Math.min(1,st.rakeTicks*.12F);
                model.setupAnim(st);
                for(int s=0;s<2;s++) {
                    var hand=trunk.getChild(s==0?"hand_right":"hand_left");
                    var a=tip(trunk,hand,-.5F);
                    var b=tip(trunk,hand,.5F);
                    float y=Math.max(a.y,b.y);
                    deepest=Math.max(deepest,y);
                    if(st.rakeTicks==10+20*s) {
                        shallowest=Math.min(shallowest,y);
                        assertEquals(s==0?.08:-.08,(a.x+b.x)/32,.045);
                        assertEquals(.33,-(a.z+b.z)/32,.055);
                        assertTrue(hand.getChild("finger").yRot*(s==0?1:-1)>.25F);
                    } else if(st.rakeTicks==15+20*s) {
                        assertTrue(y<22.3F);
                        assertTrue(Math.abs(a.x+b.x)<1.8F);
                        assertEquals(-3.7F,(a.z+b.z)/2,.55F);
                        assertTrue(Math.abs(hand.getChild("finger").yRot)<.1F);
                    } else if(st.rakeTicks==(s==0?30:10)) {
                        assertTrue(y<23F,"other claw should stay raised");
                    }
                }
            }
        }
        assertTrue(shallowest>23.7F,"missed bed at "+shallowest);
        assertTrue(deepest<24.1F,"through bed at "+deepest);
    }

    @Test void baitAndAlarmPosesRemainIndependent() {
        var root=CrayfishModel.createBodyLayer().bakeRoot();
        var model=new CrayfishModel(root);
        var hand=root.getChild("body").getChild("hand_right");
        var st=new CrayfishRenderState();
        st.rakeTicks=10;
        CrayfishRenderer.fill(st,0,0,0,0,0,1,0,false,true,.4F);
        assertEquals(0,st.rakeTicks);
        for(int mode=0;mode<4;mode++) {
            st.flip=mode==0?.4F:0;
            st.display=mode==1?1:0;
            st.hide=mode==2?1:0;
            st.inWater=mode!=3;
            st.rakeTicks=0;
            model.setupAnim(st);
            float pitch=hand.xRot,yaw=hand.yRot;
            st.rakeTicks=10;
            model.setupAnim(st);
            assertEquals(pitch,hand.xRot,.0001F);
            assertEquals(yaw,hand.yRot,.0001F);
        }
    }
}
