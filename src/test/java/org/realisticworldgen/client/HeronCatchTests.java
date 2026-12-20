package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Heron;

import static org.junit.jupiter.api.Assertions.*;

class HeronCatchTests {
    private final ModelPart root=HeronModel.createBodyLayer().bakeRoot();
    private final HeronModel model=new HeronModel(root);
    private final HeronRenderState state=new HeronRenderState();

    private ModelPart head(PoseStack pose) {
        root.translateAndRotate(pose);
        ModelPart part=root.getChild("body");
        part.translateAndRotate(pose);
        for(int i=0;i<HeronModel.NECK;i++) {
            part=part.getChild("neck"+i);
            part.translateAndRotate(pose);
        }
        ModelPart head=part.getChild("head");
        head.translateAndRotate(pose);
        return head;
    }

    @Test void heldFishStaysInTheBillThroughIdleTurnsAndPreening() {
        state.activity(Heron.Work.HOLD,.5F);
        state.neck=.45F;
        state.gape=1;
        for(int tick:new int[]{265,300,40}) {
            state.ageInTicks=tick;
            model.setupAnim(state);
            PoseStack pose=new PoseStack();
            ModelPart head=head(pose);
            ModelPart bill=head.getChild("bill_upper");
            bill.translateAndRotate(pose);
            // The passenger sits straight ahead. Keep the bill within half its width of that line.
            float x=pose.last().pose().transformPosition(new Vector3f(0,0,-2.5F/16)).x*16;
            assertEquals(0,x,.5F,"Lateral offset in pixels at tick "+tick);
            assertEquals(-.12F,bill.xRot,1e-5F);
            assertEquals(.42F,head.getChild("bill_lower").xRot,1e-5F);
        }
    }

    @Test void onlyTheDeliberateFishTurnWinsDuringAnIdlePreen() {
        state.ageInTicks=265;
        ModelPart head=head(new PoseStack());
        for(var action:new Heron.Work[]{Heron.Work.STRIKE,Heron.Work.TURN,Heron.Work.SWALLOW}) {
            state.activity(action,0);
            state.work=action==Heron.Work.TURN?1:0;
            model.setupAnim(state);
            assertEquals(state.work*.5F*Mth.sin(state.ageInTicks*.42F),head.yRot,1e-5F,action.name());
        }
        state.activity(Heron.Work.STAND,0);
        model.setupAnim(state);
        assertTrue(head.yRot>1,"Standing birds should still preen");
    }
}
