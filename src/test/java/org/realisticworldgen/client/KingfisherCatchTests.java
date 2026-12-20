package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.PlungeRules;

import static org.junit.jupiter.api.Assertions.*;

class KingfisherCatchTests {
    private final ModelPart root=KingfisherModel.createBodyLayer().bakeRoot();
    private final KingfisherModel model=new KingfisherModel(root);
    private final KingfisherRenderState bird=new KingfisherRenderState();
    private final ModelPart body=root.getChild("body"),neck=body.getChild("neck0"),head=neck.getChild("head"),
            bill=head.getChild("bill_upper"),lower=head.getChild("bill_lower"),fish=bill.getChild("fish");

    private float fishBottom() {
        var stack=new PoseStack();
        for(var part:new ModelPart[]{root,body,neck,head,bill,fish}) part.translateAndRotate(stack);
        var pose=stack.last().pose();
        float bottom=Float.NEGATIVE_INFINITY;
        for(float x:new float[]{-2,2}) for(float y:new float[]{-1,1}) for(float z:new float[]{-.5F,.5F})
            bottom=Math.max(bottom,pose.transformPosition(new Vector3f(x/16,y/16,z/16)).y*16);
        return bottom;
    }

    @Test void eachStrikeReachesThePerchWithoutDrivingTheFishThroughIt() {
        bird.carry=1;
        for(int start=0;start<120;start+=10) {
            bird.individual=start/120F;
            bird.yRot=(start%3-1)*70;
            float deepest=0;
            for(int tick=0;!PlungeRules.beatOver(tick);tick++) {
                bird.ageInTicks=start+tick;
                bird.swing=Math.round(PlungeRules.beatAt(tick)*100)/100F;
                bird.beating=bird.swing>0?1:0;
                model.setupAnim(bird);
                deepest=Math.max(deepest,fishBottom());
                if((tick+1)%PlungeRules.BEAT_SWING_TICKS==0) {
                    assertTrue(deepest>=23.4F&&deepest<=24.05F,"fish bottom at "+deepest);
                    deepest=0;
                }
            }
        }
    }

    @Test void carryingPreventsIdleCallsUntilTheSwallow() {
        bird.carry=1;
        bird.ageInTicks=22;
        model.setupAnim(bird);
        assertTrue(fish.visible);
        assertEquals(0,bill.xRot,.001F);
        assertEquals(0,lower.xRot,.001F);
        bird.carry=0;
        model.setupAnim(bird);
        assertFalse(fish.visible);
        assertTrue(lower.xRot>.1F);
    }
}
