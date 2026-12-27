package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.RaccoonRenderState.State.*;

class RaccoonCarryTests {
    private static Vector3f point(ModelPart[] chain,float x,float y,float z) {
        var stack=new PoseStack();
        for(var part:chain) part.translateAndRotate(stack);
        return stack.last().pose().transformPosition(new Vector3f(x/16,y/16,z/16)).mul(16);
    }

    /** Apply the layer anchor and the vanilla generated-item GROUND translation in model units. */
    private static Vector3f food(RaccoonModel model) {
        var kit=model.isKit();
        var anchor=kit?HeldMeat.RACCOON_KIT_HANDS:HeldMeat.RACCOON_HANDS;
        var stack=new PoseStack();
        for(var part:model.toHands()) part.translateAndRotate(stack);
        stack.translate(anchor.x()/16,anchor.y()/16,anchor.z()/16);
        anchor.turn().accept(stack);
        float scale=anchor.size()*(kit?.6F:1);
        stack.scale(scale,scale,scale);
        return stack.last().pose().transformPosition(new Vector3f(0,2F/16,0)).mul(16);
    }

    @Test void adultMuzzleStaysAttachedThroughBreathingAndHiss() {
        var root=RaccoonModel.createBodyLayer().bakeRoot();
        var model=new RaccoonModel(root);
        var state=new RaccoonRenderState();
        state.individual=0;
        state.weight=new float[RaccoonRenderState.State.values().length];
        state.weight[IDLE.ordinal()]=1;
        var muzzle=root.getChild("head").getChild("muzzle");
        boolean lifted=false;
        for(int tick=0;tick<=70;tick++) {
            state.ageInTicks=107+tick;
            state.state=tick>=1&&tick<=15?HISS:IDLE;
            RaccoonRenderer.easeTo(state.weight,state.state,1);
            model.setupAnim(state);
            lifted|=muzzle.xRot<-.45F;
            // Adult head in its own frame spans y=-1.5..1.5, z=-2..0.
            // The muzzle's upper rear corners must touch or enter it.
            for(float side:new float[]{-1.5F,1.5F}) {
                var p=point(new ModelPart[]{muzzle},side,.5F,-2F);
                assertTrue(Math.abs(p.x)<2.5F&&Math.abs(p.y)<1.5F&&p.z>=-2.0001F&&p.z<=0,
                        "detached muzzle at "+tick+" "+p);
            }
            assertTrue(muzzle.z>=0&&muzzle.z<.137F);
            if(muzzle.xRot>=0) assertEquals(0,muzzle.z,.0001F);
        }
        assertTrue(lifted);
    }

    @Test void bothPawsGripTheItemThroughTheWholeWashAndBite() {
        for(boolean kit:new boolean[]{false,true}) {
            var root=(kit?RaccoonModel.createKitLayer():RaccoonModel.createBodyLayer()).bakeRoot();
            var model=new RaccoonModel(root);
            var state=new RaccoonRenderState();
            state.isBaby=state.kit=kit;
            for(var pose:new RaccoonRenderState.State[]{DOUSE,EAT}) {
                state.state=pose;
                for(int tick=0;tick<RaccoonModel.DOUSE_PERIOD;tick++) {
                    state.ageInTicks=tick;
                    model.setupAnim(state);
                    var centre=food(model);
                    var left=point(new ModelPart[]{root,root.getChild("fore_l")},kit?-1:-.5F,kit?4:3,0);
                    var right=point(new ModelPart[]{root,root.getChild("fore_r")},kit?1:.5F,kit?4:3,0);
                    assertEquals(0,centre.x,.01F);
                    assertTrue(left.x>=0&&left.x<=.06F&&right.x<=0&&right.x>=-.06F,
                            "gap between palms "+left.distance(right));
                    assertTrue(left.distance(centre)<1&&right.distance(centre)<1,"food left the palms");
                    assertEquals((left.y+right.y)/2,centre.y,.6F);
                    assertEquals((left.z+right.z)/2,centre.z,.6F);
                }
            }
            state.state=IDLE;
            model.setupAnim(state);
            assertEquals(kit?2.5F:1.25F,root.getChild("fore_l").x,.001F);
        }
    }

    @Test void switchingFromWashToBiteKeepsTheItemInBothPawsAndRestoresTheWalk() {
        for(boolean kit:new boolean[]{true,false}) {
            var root=(kit?RaccoonModel.createKitLayer():RaccoonModel.createBodyLayer()).bakeRoot();
            var model=new RaccoonModel(root);
            var state=new RaccoonRenderState();
            state.isBaby=state.kit=kit;
            state.weight=new float[RaccoonRenderState.State.values().length];
            state.weight[DOUSE.ordinal()]=1;
            for(int tick=0;tick<30;tick++) {
                state.ageInTicks=tick;
                RaccoonRenderer.easeTo(state.weight,EAT,1);
                model.setupAnim(state);
                assertTrue(RaccoonModel.inHands(state));
                for(String paw:new String[]{"fore_l","fore_r"}) {
                    var tip=point(new ModelPart[]{root,root.getChild(paw)},0,kit?4:3,0);
                    assertTrue(tip.distance(food(model))<1.1F);
                }
            }
            RaccoonRenderer.easeTo(state.weight,WALK,RaccoonRenderer.EASE_TICKS);
            model.setupAnim(state);
            assertFalse(RaccoonModel.inHands(state));
            assertEquals(1F,root.getChild("fore_l").yScale);
            assertEquals(1F,root.getChild("fore_r").yScale);
        }
    }

    @Test void eatingBringsTheFoodToEachMuzzle() {
        for(boolean kit:new boolean[]{true,false}) {
            var root=(kit?RaccoonModel.createKitLayer():RaccoonModel.createBodyLayer()).bakeRoot();
            var model=new RaccoonModel(root);
            var state=new RaccoonRenderState();
            state.isBaby=state.kit=kit;
            state.state=EAT;
            for(int tick=0;tick<40;tick++) {
                state.ageInTicks=tick;
                model.setupAnim(state);
                var nose=point(model.toMouth(),0,kit?.75F:1,kit?-2:-3);
                var centre=food(model);
                assertTrue(centre.y>=nose.y-.1F&&centre.distance(nose)<1.1F,
                        ()->"kit="+kit+" muzzle "+nose+" food "+centre);
            }
        }
    }
}
