package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class SeaOtterRaftPoseTests {
    private final ModelPart root=SeaOtterModel.createBodyLayer().bakeRoot();
    private final SeaOtterModel model=new SeaOtterModel(root);

    // The centre of the baked paw's forward face, in model units relative to the otter's centre line.
    private Vector3f paw(SeaOtterRenderState state,String side) {
        model.setupAnim(state);
        var stack=new PoseStack();
        var body=root.getChild("body");
        var arm=body.getChild("arm_"+side);
        body.translateAndRotate(stack);
        arm.translateAndRotate(stack);
        var centre=new Vector3f();
        arm.getChild("paw_"+side).visit(stack,(pose,path,index,cube)->
                pose.pose().transformPosition((cube.minX+cube.maxX)/32,(cube.minY+cube.maxY)/32,cube.minZ/16,centre));
        return centre.mul(16);
    }

    @Test void opposedPawsTouchAcrossBothRollDirectionsWhileBreathing() {
        var a=new SeaOtterRenderState();
        var b=new SeaOtterRenderState();
        a.back=b.back=1;
        a.raftSide=1;
        b.raftSide=-1;
        b.individual=.5F;
        for(int rollA:new int[]{-1,1}) for(int rollB:new int[]{-1,1}) {
            a.rollSide=rollA;
            b.rollSide=rollB;
            for(int tick=0;tick<100;tick+=4) {
                a.ageInTicks=b.ageInTicks=tick;
                var left=paw(a,"l");
                var right=paw(b,"r");
                assertTrue(left.x>0&&right.x<0);
                float overlap=left.x-(.97F*16+right.x);
                assertTrue(overlap>=0&&overlap<.4F,"paw overlap in model units "+overlap);
                assertEquals(left.y,right.y,.5F);
                assertEquals(left.z,right.z,.25F);
            }
        }
    }

    @Test void onlyTheInnerPawReachesAndTheRestingPoseReturns() {
        var s=new SeaOtterRenderState();
        s.back=1;
        for(int sign:new int[]{-1,1}) {
            String inner=sign==1?"l":"r",outer=sign==1?"r":"l";
            var relaxed=paw(s,outer);
            var start=paw(s,inner);
            var previous=start;
            for(int step=1;step<=32;step++) {
                s.raftSide=sign*step/32F;
                var next=paw(s,inner);
                assertTrue(previous.distance(next)<.65F,"discontinuous reach at "+step);
                assertEquals(relaxed,paw(s,outer));
                previous=next;
            }
            assertTrue(previous.distance(start)>3);
            s.raftSide=0;
            assertEquals(start,paw(s,inner));
        }
    }

    @Test void aStaleLinkCannotOverrideOtherPoses() {
        for(var change:List.<Consumer<SeaOtterRenderState>>of(
                s->s.isBaby=true,s->s.riding=true,s->s.carrying=true,s->s.prey=1,s->s.back=0,s->s.land=1,
                s->s.alarm=1,s->s.forage=1,s->s.groom=1,s->s.eat=1,s->s.crack=1,
                s->s.wrap=1,s->s.wrapping=1,s->s.sleep=1,s->s.haul=1,s->s.shake=1)) {
            var s=new SeaOtterRenderState();
            s.back=1;
            change.accept(s);
            var expected=paw(s,"l");
            s.raftSide=1;
            assertEquals(expected,paw(s,"l"));
        }
    }
}
