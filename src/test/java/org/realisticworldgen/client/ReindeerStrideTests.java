package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.WalkAnimationState;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReindeerStrideTests {
    @Test void calfHoovesHoldTheirGround() {checkGaits(true);}
    @Test void adultHoovesHoldTheirGround() {checkGaits(false);}

    private static void checkGaits(boolean calf) {
        check(calf,.0625F,false,ReindeerModel.WALK.ground());
        check(calf,.1875F,false,ReindeerModel.TROT.ground());
        check(calf,.23F,true,ReindeerModel.GALLOP.ground());
    }

    // A2. Detect stance from the baked sole rather than the model's gait phase.
    private static void check(boolean calf,float blocksPerTick,boolean running,float stride) {
        var root=(calf?ReindeerModel.createCalfLayer():ReindeerModel.createBodyLayer()).bakeRoot();
        var model=new ReindeerModel(root,calf);
        var body=root.getChild("body");
        var state=new ReindeerRenderState();
        state.isBaby=calf;
        state.antlered=!calf;
        state.individual=.27F;
        state.run=running?1:0;
        float scale=calf?ReindeerRenderer.CALF:1;
        var walk=new WalkAnimationState();
        for(int t=0;t<40;t++)walk.update(blocksPerTick*4,.4F,calf?3:1);
        var pose=new PoseStack();
        var sole=new Vector3f();
        var feet=new Contact[]{new Contact(),new Contact(),new Contact(),new Contact()};
        int ticks=128;
        for(int tick=0;tick<ticks;tick++) {
            walk.update(blocksPerTick*4,.4F,calf?3:1);
            for(int frame=0;frame<8;frame++) {
                float partial=frame/8F;
                state.ageInTicks=40+tick+partial;
                state.walkAnimationPos=walk.position(partial);
                state.walkAnimationSpeed=walk.speed(partial);
                model.setupAnim(state);
                float travel=(tick+partial)*blocksPerTick*16;
                pose.pushPose();
                body.translateAndRotate(pose);
                for(int i=0;i<4;i++) {
                    pose.pushPose();
                    var thigh=body.getChild("thigh"+i);
                    var shank=thigh.getChild("shank");
                    thigh.translateAndRotate(pose);
                    shank.translateAndRotate(pose);
                    shank.getChild("hoof").translateAndRotate(pose);
                    pose.last().pose().transformPosition(0,2F/16,calf?0:-.5F/16,sole);
                    feet[i].sample(travel,(24-sole.y*16)*scale,sole.z*16*scale-travel);
                    pose.popPose();
                }
                pose.popPose();
            }
        }
        // One touchdown per leg and cycle. Allow partial strides at both endpoints.
        float cycles=ticks*blocksPerTick*16/(stride*scale);
        for(var foot:feet)assertEquals(cycles,foot.completed,2);
    }

    private static final class Contact {
        boolean down;
        int completed;
        float start,last,min,max;

        void sample(float distance,float height,float z) {
            if(height>.25F) {
                if(down&&last-start>1.5F) {
                    float limit=(last-start)*.25F+.05F;
                    assertTrue(max-min<=limit,()->"Planted hoof moved "+(max-min)+" units, limit "+limit);
                    completed++;
                }
                down=false;
                return;
            }
            if(!down) {
                start=distance;
                min=max=z;
                down=true;
            }
            last=distance;
            min=Math.min(min,z);
            max=Math.max(max,z);
        }
    }
}
