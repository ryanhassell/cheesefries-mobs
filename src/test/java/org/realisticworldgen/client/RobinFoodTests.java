package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RobinFoodTests {
    private final ModelPart root=RobinModel.createBodyLayer().bakeRoot();
    private final RobinModel model=new RobinModel(root);
    private final RobinRenderState bird=new RobinRenderState();
    private final ModelPart body=root.getChild("body"),neck=body.getChild("neck0"),head=neck.getChild("head"),
            bill=head.getChild("bill_upper"),worm=bill.getChild("grub");

    private Vector3f point(float x,float y,float z) {
        var stack=new PoseStack();
        for(var part:new ModelPart[]{root,body,neck,head,bill,worm}) part.translateAndRotate(stack);
        return stack.last().pose().transformPosition(new Vector3f(x/16,y/16,z/16)).mul(16);
    }

    @Test void catchStaysInTheBillUntilDelivery() {
        bird.carrying=true;
        for(float flight:new float[]{0,.5F,1,.25F,0}) {
            bird.fly=flight;
            bird.ageInTicks+=7;
            model.setupAnim(bird);
            var beak=point(0,0,0);
            var end=point(0,0,-4);
            assertTrue(worm.visible);
            assertTrue(beak.distance(end)>1.5F,"worm disappeared");
            assertTrue(end.y>beak.y+1,"free end should hang below the beak");
        }
        bird.carrying=false;
        model.setupAnim(bird);
        assertFalse(worm.visible,"reusing the model must clear the catch");
        bird.carrying=true;
        model.setupAnim(bird);
        assertTrue(worm.visible);
    }

    @Test void pullingStretchesTowardTheGroundWithoutBuryingTheFreeEnd() {
        bird.pulling=1;
        for(int tick=0;tick<60;tick+=3) {
            bird.ageInTicks=tick;
            bird.yRot=tick*3-90;
            float last=0;
            for(int i=0;i<=10;i++) {
                bird.pull=i/10F;
                model.setupAnim(bird);
                var beak=point(0,0,0);
                var end=point(0,0,-4);
                assertTrue(worm.visible);
                assertTrue(beak.distance(end)>last);
                last=beak.distance(end);
                assertTrue(end.y>beak.y,"worm points up during tug "+bird.pull);
                for(float x:new float[]{-.5F,.5F}) for(float y:new float[]{-.5F,.5F})
                    assertTrue(point(x,y,-4).y<=24.05F,"corner below ground during tug "+bird.pull);
            }
        }
    }
}
