package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Ibex;
import org.realisticworldgen.fabric.mob.ClashGoal;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class IbexMotionContactTests {
    private final ModelPart root=IbexModel.createBodyLayer().bakeRoot();
    private final IbexModel model=new IbexModel(root);
    private final IbexRenderState state=new IbexRenderState();
    private final PoseStack stack=new PoseStack();
    private final Vector3f point=new Vector3f();
    private final float[] soles=new float[4];

    // Measure the actual posed vertices independently of the projection used by the model.
    private float deepest() {
        model.setupAnim(state);
        Arrays.fill(soles,0);
        root.visit(stack,(pose,path,index,cube)->{
            if(!path.contains("/hoof"))return;
            int leg=path.charAt(path.length()-1)-'0';
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                soles[leg]=Math.max(soles[leg],16*point.y);
            }
        });
        for(float y:soles)assertTrue(y>0);
        return Math.max(Math.max(soles[0],soles[1]),Math.max(soles[2],soles[3]));
    }

    @Test void chargeStaysOnTheLedgeWhileTheForelegsUnfold() {
        state.male=true;
        state.individual=.13F;
        state.work=Ibex.Work.REAR;
        for(int i=0;i<ClashGoal.REAR;i++) {
            state.ageInTicks=200+i;
            state.rear=Math.min(1,state.rear+.11F);
            deepest();
        }
        assertTrue(soles[0]<12&&soles[1]<12);
        state.work=Ibex.Work.CHARGE;
        for(int i=0;i<ClashGoal.CHARGE;i++) {
            float previous=state.rear;
            float next=Math.max(.35F,previous-.11F);
            state.walkAnimationSpeed=Math.min(1,(i+1)*.25F);
            for(int j=0;j<4;j++) {
                state.ageInTicks=200+ClashGoal.REAR+i+.25F*j;
                state.walkAnimationPos+=.25F*state.walkAnimationSpeed;
                state.rear=previous+(next-previous)*(.25F*j);
                assertEquals(24,deepest(),.001F);
            }
            state.rear=next;
        }
        assertTrue(Math.max(soles[0],soles[1])>20);
    }

    @Test void wideHoovesClearRockWithoutLosingTheHighStep() {
        state.individual=.13F;
        for(boolean kid:new boolean[]{false,true}) {
            state.isBaby=state.kid=kid;
            float walkLift=0;
            for(var work:new Ibex.Work[]{Ibex.Work.WALK,Ibex.Work.CLIMB}) {
                state.work=work;
                state.walkAnimationSpeed=.8F;
                float lift=0;
                for(int i=0;i<192;i++) {
                    state.ageInTicks=240+i*.25F;
                    state.walkAnimationPos=i*.2F;
                    float y=deepest();
                    assertTrue(y<=24.001F&&y>=23.5F);
                    lift=Math.max(lift,24-Math.min(soles[0],soles[1]));
                }
                if(work==Ibex.Work.WALK)walkLift=lift;
                else assertTrue(walkLift>.25F&&lift>walkLift+1);
            }
        }
    }
}
