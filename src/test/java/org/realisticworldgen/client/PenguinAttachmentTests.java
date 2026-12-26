package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PenguinAttachmentTests {
    @Test void swimmingAdelieWebsTouchTheBellyAndRemainVisible() {
        for(var design:new PenguinModel.Design[]{PenguinModel.Design.ADELIE,PenguinModel.Design.ADELIE_CHICK}) {
            var root=PenguinModel.createBodyLayer(design).bakeRoot();
            var model=new PenguinModel(root,design);
            var body=root.getChild("body");
            var state=new PenguinRenderState();
            state.isBaby=design.chick;
            state.wet=1;
            for(int frame=0;frame<32;frame++) {
                state.beat=frame/32F;
                state.dive=frame<16?0:1;
                state.ageInTicks=100+frame;
                model.setupAnim(state);
                for(String side:new String[]{"left","right"}) {
                    // Visit from the hip to measure the web in the torso's local coordinates.
                    var reach=new float[]{Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY};
                    var point=new Vector3f();
                    body.getChild("thigh_"+side).visit(new PoseStack(),(pose,path,index,box)->{
                        if(!path.endsWith("/foot_"+side))return;
                        for(var face:box.polygons)for(var v:face.vertices()) {
                            pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                            reach[0]=Math.min(reach[0],point.y*16);
                            reach[1]=Math.max(reach[1],point.y*16);
                        }
                    });
                    // Both Adélie bodies end at local Y 5.15.
                    assertTrue(reach[0]<5.15F&&reach[1]>5.15F,design+" "+side+" "+reach[0]+".."+reach[1]);
                }
            }
            state.wet=state.dive=0;
            state.upright=1;
            model.setupAnim(state);
            for(String side:new String[]{"left","right"})
                assertEquals(PenguinModel.HIP_Y,body.getChild("thigh_"+side).y);
        }
    }

    @Test void adelieHopKeepsTheHeelAttachedAsWaterPoseFades() {
        for(var design:new PenguinModel.Design[]{PenguinModel.Design.ADELIE,PenguinModel.Design.ADELIE_CHICK}) {
            var root=PenguinModel.createBodyLayer(design).bakeRoot();
            var model=new PenguinModel(root,design);
            var body=root.getChild("body");
            var state=new PenguinRenderState();
            state.isBaby=design.chick;
            for(int tick=6;tick<=11;tick++) {
                state.wet=1-.09F*tick;
                state.upright=Math.min(1,.10F*tick);
                state.hop=(tick-1)*100/16/100F;
                state.ageInTicks=700+tick;
                model.setupAnim(state);
                for(String side:new String[]{"left","right"}) {
                    float[] heel={Float.NaN};
                    body.getChild("thigh_"+side).visit(new PoseStack(),(pose,path,index,box)->{
                        if(!path.endsWith("/foot_"+side))return;
                        // The rear edge is closest to the ankle. A buried toe alone can mask a gap.
                        var p=new Vector3f(0,box.minY/16,box.maxZ/16);
                        pose.pose().transformPosition(p);
                        heel[0]=16*p.y;
                    });
                    assertTrue(heel[0]<5.15F,design+" "+side+" heel "+heel[0]);
                }
            }
        }
    }

    @Test void callingAndCarryingUseSeparateBillAndAccessoryPivots() {
        for(var design:PenguinModel.Design.values()) {
            var root=PenguinModel.createBodyLayer(design).bakeRoot();
            var model=new PenguinModel(root,design);
            var head=root.getChild("body").getChild("head");
            var upper=head.getChild("bill_upper");
            var lower=head.getChild("bill_lower");
            var stone=upper.getChild("pebble");
            var state=new PenguinRenderState();
            state.upright=1;
            model.setupAnim(state);
            assertEquals(0F,stone.xScale);
            assertEquals(design==PenguinModel.Design.EMPEROR,root.hasChild("egg"));
            if(design==PenguinModel.Design.EMPEROR) {
                assertFalse(root.getChild("egg").visible);
                state.egg=state.pouch=1;
                model.setupAnim(state);
                assertTrue(root.getChild("egg").visible);
            } else if(design==PenguinModel.Design.ADELIE) {
                state.pebble=1;
                model.setupAnim(state);
                assertEquals(1F,stone.xScale);
                assertTrue(lower.xRot>upper.xRot+.2F);
            }
            if(!design.chick) {
                state.egg=state.pouch=state.pebble=0;
                state.call=1;
                float wide=0;
                for(int i=0;i<56;i++) {
                    state.callPhase=i/56F;
                    state.ageInTicks=i;
                    model.setupAnim(state);
                    assertEquals(0F,stone.xScale);
                    if(root.hasChild("egg"))assertFalse(root.getChild("egg").visible);
                    wide=Math.max(wide,lower.xRot-upper.xRot);
                }
                assertTrue(wide>.3F);
            }
        }
    }
}
