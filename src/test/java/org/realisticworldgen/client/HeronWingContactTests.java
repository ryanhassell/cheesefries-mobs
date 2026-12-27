package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HeronWingContactTests {
    // Both points are inside the inflated upper wing, even with the wrist folded.
    // A point strictly inside the trunk as well proves contact, including on a glide.
    private static boolean inside(PoseStack stack,float y) {
        var p=stack.last().pose().transformPosition(0,y/16,0,new Vector3f()).mul(16);
        return Math.abs(p.x)<3 && Math.abs(p.y)<2.5F && Math.abs(p.z)<5.5F;
    }

    private static void check(ModelPart body,String side) {
        var stack=new PoseStack();
        var wing=body.getChild("wing_"+side);
        wing.translateAndRotate(stack);
        wing.getChild("arm_"+side).translateAndRotate(stack);
        assertTrue(inside(stack,0)||inside(stack,.64F),side+" shoulder lost contact");
    }

    @Test void bothShouldersStaySeatedThroughGlideAndFold() {
        var model=new HeronModel(HeronModel.createBodyLayer().bakeRoot());
        var body=model.root().getChild("body");
        for(int chick=0;chick<=1;chick++) {
            var s=new HeronRenderState();
            s.chick=chick;
            s.isBaby=chick==1;
            for(int i=0;i<=100;i++) {
                s.ageInTicks=77+i;
                s.beat=.849F;
                s.fly=1-i/100F;
                model.setupAnim(s);
                check(body,"right");
                check(body,"left");
            }
            assertEquals(3.24F,body.getChild("wing_right").x);
            assertEquals(-3.24F,body.getChild("wing_left").x);
        }
    }

    @Test void flightDoesNotMoveFoldedShouldersOrAccumulate() {
        var model=new HeronModel(HeronModel.createBodyLayer().bakeRoot());
        var wing=model.root().getChild("body").getChild("wing_right");
        var s=new HeronRenderState();
        s.fly=1;
        model.setupAnim(s);
        float spread=wing.x;
        for(int i=0;i<12;i++) {
            s.beat=i/12F;
            model.setupAnim(s);
            assertEquals(spread,wing.x);
        }
        s.fly=.15F;
        s.roost=1;
        model.setupAnim(s);
        assertEquals(3.24F,wing.x);
    }
}
