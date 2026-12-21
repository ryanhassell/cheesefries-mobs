package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KomodoScentPoseTests {
    private static float edge(int axis,float sign,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] max={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                max[0]=Math.max(max[0],sign*p.get(axis));
            }
        });
        return max[0];
    }
    private final KomodoRenderer.Model m=new KomodoRenderer.Model(KomodoRenderer.Model.layer().bakeRoot());
    private final KomodoRenderer.State s=new KomodoRenderer.State();

    private float snout() {
        var stack=new PoseStack();
        m.body.translateAndRotate(stack);
        m.neck.translateAndRotate(stack);
        m.head.translateAndRotate(stack);
        // The tongue pivot is fixed at the front of the upper jaw, even when retracted.
        return 24-stack.last().pose().transformPosition(new Vector3f(m.tongue.x,m.tongue.y,m.tongue.z).div(16)).y*16;
    }

    @Test void liftsSnoutAndSamplesSeveralTimesWithoutSteppingOrGaping() {
        s.grounded=true;
        for(int yaw:new int[]{-32,0,32}) {
            s.yRot=yaw;
            int beats=0;
            boolean visible=false;
            for(int frame=0;frame<40;frame++) {
                s.ageInTicks=frame;
                s.sniff=0;
                m.setupAnim(s);
                float idle=snout();
                for(int i=1;i<=5;i++) {
                    s.sniff=i/5F;
                    m.setupAnim(s);
                    assertTrue(snout()>idle+3.2F*s.sniff);
                    assertTrue(Math.abs(m.jaw.xRot)<.04F);
                    for(var leg:new ModelPart[][]{{m.arm_r,m.foot_r},{m.arm_l,m.foot_l},
                            {m.thigh_r,m.paw_r},{m.thigh_l,m.paw_l}}) {
                        assertEquals(24,edge(1,1,m.body,leg[0],leg[1],leg[1].getChild("claws")),.13);
                    }
                }
                if(!visible&&m.tongue.visible)beats++;
                visible=m.tongue.visible;
            }
            assertEquals(3,beats);
        }
    }

    @Test void movementBaskingAndHuntingMaskResidualLiftAndFlick() {
        for(int action=0;action<6;action++) {
            s.grounded=action!=0;
            s.walkAnimationSpeed=action==1?.3F:0;
            s.bask=action==2?.6F:0;
            s.gape=action==3?.4F:0;
            s.snap=action==4?.2F:0;
            s.trail=action==5?.1F:0;
            for(int t=0;t<40;t++) {
                s.ageInTicks=t;
                s.sniff=0;
                m.setupAnim(s);
                float neck=m.neck.xRot,head=m.head.xRot,jaw=m.jaw.xRot,scale=m.tongue.zScale;
                boolean flick=m.tongue.visible;
                s.sniff=1;
                m.setupAnim(s);
                assertEquals(neck,m.neck.xRot);
                assertEquals(head,m.head.xRot);
                assertEquals(jaw,m.jaw.xRot);
                assertEquals(scale,m.tongue.zScale);
                assertEquals(flick,m.tongue.visible);
            }
        }
    }
}
