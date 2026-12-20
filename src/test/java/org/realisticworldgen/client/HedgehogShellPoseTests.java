package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Hedgehog;

import static org.junit.jupiter.api.Assertions.*;

class HedgehogShellPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Rig {
        final HedgehogModel model=new HedgehogModel(HedgehogModel.createBodyLayer().bakeRoot());
        final HedgehogRenderState state=new HedgehogRenderState();
        final PoseStack pose=new PoseStack();
        final Vector3f point=new Vector3f();
        float floor,nose,front,hood,support;

        void frame(float time,float snout,float individual) {
            int tick=Math.min(Hedgehog.SHELL_TICKS,1+(int)time);
            HedgehogRenderer.fill(state,0,snout,individual,tick,time+1-tick);
            assertEquals(time,state.shellTime,1e-5);
            model.setupAnim(state);
            floor=nose=front=hood=support=10;
            model.root().visit(pose,(matrix,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    float y=1.5F-point.y;
                    floor=Math.min(floor,y);
                    if(path.endsWith("/snout")) {
                        nose=Math.min(nose,y);
                        front=Math.min(front,point.z);
                    }
                    if(path.endsWith("/hood")) hood=Math.min(hood,point.z);
                    if(path.contains("/leg")) support=Math.min(support,y);
                }
            });
        }
    }

    @Test void aQuickRecoilThenTwoLowerSniffs() {
        var rig=new Rig();
        rig.state.ageInTicks=140;
        rig.frame(0,.5F,0);
        float start=rig.nose,reach=rig.front;
        rig.frame(4,.5F,0);
        assertTrue(rig.nose>start+.045F&&rig.front>reach+.02F,"nose lifts and draws under the brow");
        rig.frame(18,.5F,0);
        float between=rig.nose;
        for(int dip:new int[]{14,22}) {
            rig.frame(dip,.5F,0);
            assertTrue(rig.nose<between-.018F,"sniff "+dip);
        }
        rig.frame(Hedgehog.SHELL_TICKS,.5F,0);
        assertEquals(start,rig.nose,1e-5);
        assertEquals(reach,rig.front,1e-5);
    }

    @Test void evenTheLowestChewLeavesRoomForTheCheekAndNose() {
        var rig=new Rig();
        for(int phase=0;phase<6;phase++) for(int yaw:new int[]{-60,0,60}) for(float speed:new float[]{0,.8F}) {
            rig.state.yRot=yaw;
            rig.state.walkAnimationSpeed=speed;
            rig.state.walkAnimationPos=phase*.65F;
            float previous=0;
            for(int i=0;i<=Hedgehog.SHELL_TICKS*2;i++) {
                rig.state.ageInTicks=140+phase*19+i*.5F;
                rig.frame(i*.5F,1F,phase/16F);
                assertEquals(0,rig.floor,.0001F,"no part below the paws");
                assertEquals(0,rig.support,.0001F,"paw support");
                assertTrue(rig.nose>.005F&&rig.hood-rig.front>.08F,"nose visible above the floor");
                if(i>0) assertTrue(Math.abs(previous-rig.nose)<.03F,"smooth half tick");
                previous=rig.nose;
            }
        }
    }

    @Test void aCurlShoulderOrNextAnimalClearsTheReactionOnAReusedState() {
        var s=new HedgehogRenderState();
        HedgehogRenderer.fill(s,0,.8F,.4F,5,.5F);
        assertEquals(4.5F,s.shellTime);
        for(float ball:new float[]{.17F,Hedgehog.PEEK,1F}) {
            HedgehogRenderer.fill(s,ball,.8F,.4F,5,.5F);
            assertEquals(0F,s.shellTime);
            assertEquals(ball==Hedgehog.PEEK?1F:0F,s.peek);
        }
        s.onShoulder=true;
        HedgehogRenderer.fill(s,0,.8F,.4F,5,.5F);
        assertEquals(0F,s.shellTime);
        assertEquals(0F,s.snout);
        s.onShoulder=false;
        HedgehogRenderer.fill(s,0,.8F,.4F,15,.5F);
        assertTrue(s.shellTime>0);
        HedgehogRenderer.fill(s,0,.8F,.4F);
        assertEquals(0F,s.shellTime);
    }
}
