package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PenguinDryingPoseTests {
    private record Frame(float head,float turn,float tip,float wings,float foot) {}

    private Frame measure(PenguinModel model,PenguinRenderState state,float phase) {
        state.drying=phase;
        model.setupAnim(state);
        var body=model.root().getChild("body");
        var stack=new PoseStack();
        var part=body;
        part.translateAndRotate(stack);
        for(String name:new String[]{"thigh_right","shank_right","foot_right"}) {
            part=part.getChild(name);
            part.translateAndRotate(stack);
        }
        var ankle=stack.last().pose().transformPosition(0,0,0,new Vector3f());
        return new Frame(body.getChild("head").yRot,body.yRot,body.getChild("tail").yRot,
                body.getChild("wing_left").xRot-body.getChild("wing_right").xRot,ankle.y);
    }

    @Test void bothAdultsShakeHeadFirstWithPlantedFeetAndFollowThrough() {
        for(var design:PenguinModel.Design.values()) {
            if(design.chick) continue;
            var model=new PenguinModel(PenguinModel.createBodyLayer(design).bakeRoot(),design);
            var state=new PenguinRenderState();
            state.upright=1;
            int lead=0,follow=0,tail=0,crossings=0;
            float sign=0,maxWing=0,lastYaw=0;
            for(int i=0;i<=80;i++) {
                state.ageInTicks=100+i*.25F;
                var control=measure(model,state,0);
                var frame=measure(model,state,i/80F);
                if(i==0||i==80) assertEquals(control,frame);
                float head=frame.head-control.head;
                assertEquals(control.foot,frame.foot,.0001F);
                assertTrue(Math.abs(head-lastYaw)<.15F);
                lastYaw=head;
                if(lead==0&&head>.001) lead=i;
                if(follow==0&&frame.turn-control.turn>.001) follow=i;
                if(tail==0&&frame.tip-control.tip>.001) tail=i;
                maxWing=Math.max(maxWing,Math.abs(frame.wings-control.wings));
                if(Math.abs(head)>.005) {
                    if(head*sign<0) crossings++;
                    sign=head;
                }
            }
            assertTrue(lead>0&&lead<follow&&follow<tail);
            assertTrue(maxWing>.25F);
            assertEquals(design==PenguinModel.Design.ADELIE?7:5,crossings);
        }
    }

    @Test void neitherChickNorAnyOccupiedPoseCanPickUpTheShake() {
        for(var design:PenguinModel.Design.values()) {
            var model=new PenguinModel(PenguinModel.createBodyLayer(design).bakeRoot(),design);
            for(int flag=0;flag<=10;flag++) {
                if(flag==0&&!design.chick) continue;
                var state=new PenguinRenderState();
                state.upright=1;
                switch(flag) {
                    case 1->state.hop=.3F;
                    case 2->state.wet=.5F;
                    case 3->state.pebble=1;
                    case 4->state.egg=1;
                    case 5->state.pouch=1;
                    case 6->state.huddle=1;
                    case 7->state.call=1;
                    case 8->state.brood=1;
                    case 9->state.belly=1;
                    case 10->state.arc=1;
                }
                assertEquals(measure(model,state,0),measure(model,state,.43F));
            }
        }
    }
}
