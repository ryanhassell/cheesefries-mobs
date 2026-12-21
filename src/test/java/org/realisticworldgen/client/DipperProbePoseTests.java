package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DipperProbePoseTests {
    private final DipperModel model=new DipperModel(DipperModel.createBodyLayer().bakeRoot(),false);
    private final DipperRenderState state=new DipperRenderState();

    private float[] frame(float depth) {
        state.probe=depth;
        model.setupAnim(state);
        float[] low={0,0,0,0};
        var p=new Vector3f();
        model.root().visit(new PoseStack(),(pose,path,i,cube)->{
            int part=path.endsWith("/bill_upper")?0:path.endsWith("/foot_left")?1:path.endsWith("/foot_right")?2:3;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p).mul(16);
                low[part]=Math.max(low[part],p.y);
            }
        });
        return low;
    }

    @Test void billAndFeetReachTheBedTogetherWithoutDiggingThroughIt() {
        state.under=1;
        for(int n=0;n<32;n++) {
            state.walkAnimationPos=n*.25F;
            var start=frame(0);
            assertTrue(start[0]<22);
            for(int i=1;i<=16;i++) {
                var low=frame(i/16F);
                for(float y:low)assertTrue(y<=24.001F,"below bed "+y);
                if(i==16)for(int j=0;j<3;j++)assertEquals(24,low[j],.025F);
            }
            assertArrayEquals(start,frame(0),.0001F);
        }
    }

    @Test void noFalseDipOnTheStoneDuringDescentInFlightOrWhenBegging() {
        for(float under:new float[]{0,.4F,.9F}) {
            state.under=under;
            assertArrayEquals(frame(0),frame(1),.0001F);
        }
        state.under=1;
        state.fly=.2F;
        assertArrayEquals(frame(0),frame(1),.0001F);
        state.fly=0;
        state.isBaby=true;
        state.chick=state.beg=1;
        assertArrayEquals(frame(0),frame(1),.0001F);
    }
}
