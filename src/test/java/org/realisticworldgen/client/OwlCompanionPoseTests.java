package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OwlCompanionPoseTests {
    private static HuntingOwlModel model(boolean snowy) {
        return new HuntingOwlModel((snowy?HuntingOwlModel.snowy():HuntingOwlModel.barn()).bakeRoot(),snowy);
    }

    private static List<Vector3f> feet(HuntingOwlModel owl) {
        var points=new ArrayList<Vector3f>();
        owl.root().visit(new PoseStack(),(stack,path,index,cube)->{
            if(!path.contains("/foot_"))return;
            for(var face:cube.polygons)for(var v:face.vertices())
                points.add(stack.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()));
        });
        return points;
    }

    @Test void roostAndSnackLeaveTheTalonsPlanted() {
        for(boolean snowy:new boolean[]{false,true}) {
            var owl=model(snowy);
            var state=new HuntingOwlModel.State();
            var body=owl.root().getChild("body");
            var head=body.getChild("head");
            owl.setupAnim(state);
            var planted=feet(owl);
            assertFalse(planted.isEmpty());
            float standing=body.y;
            for(int step=0;step<=48;step++) {
                state.rest=Math.min(1,step/10F);
                state.ageInTicks=step;
                state.treat=step/48F;
                owl.setupAnim(state);
                var positions=feet(owl);
                for(int i=0;i<planted.size();i++)assertTrue(positions.get(i).distance(planted.get(i))<.0001F);
            }
            assertTrue(body.y>standing+.8F);
            assertTrue(Math.abs(head.yRot)>.6F);
        }
    }

    @Test void distinctHeadTiltsThenBiteAndSwallowWithoutChangingFlight() {
        for(boolean snowy:new boolean[]{false,true}) {
            var owl=model(snowy);
            var state=new HuntingOwlModel.State();
            var body=owl.root().getChild("body");
            var head=body.getChild("head");
            state.treat=.14F;
            owl.setupAnim(state);
            assertEquals(snowy?.22F:.46F,Math.abs(head.zRot),.0001F);
            state.treat=.27F;
            owl.setupAnim(state);
            float bite=head.xRot;
            state.treat=.66F;
            owl.setupAnim(state);
            assertTrue(bite-head.xRot>.8F);
            for(int phase=0;phase<3;phase++) {
                state.launch=phase==0?.25F:0;
                state.fly=phase==1?1:0;
                state.land=phase==2?.8F:0;
                state.treat=state.rest=0;
                owl.setupAnim(state);
                float y=body.y,pitch=head.xRot;
                state.treat=.27F;
                state.rest=1;
                owl.setupAnim(state);
                assertEquals(y,body.y);
                assertEquals(pitch,head.xRot);
            }
        }
    }
}
