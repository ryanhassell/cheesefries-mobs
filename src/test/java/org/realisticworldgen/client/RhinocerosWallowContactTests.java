package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WhiteRhinoceros.Work;
import org.realisticworldgen.fabric.mob.WallowGoal;

import static org.junit.jupiter.api.Assertions.*;

class RhinocerosWallowContactTests {
    private final ModelPart root=RhinocerosModel.createBodyLayer().bakeRoot();
    private final RhinocerosModel model=new RhinocerosModel(root,false);
    private final RhinocerosRenderState state=new RhinocerosRenderState();

    private void pose(float tick,float age) {
        state.work=Work.WALLOW;
        state.wallow=tick/WallowGoal.TOTAL;
        state.ageInTicks=age;
        model.setupAnim(state);
    }

    @Test void bothLowerFeetStayOnTheCollisionPlaneThroughFoldingRollingAndRising() {
        // The model origin follows the feet on both dirt and the lower mud surface.
        for(int step=0;step<=2*WallowGoal.TOTAL;step++) {
            float tick=step*.5F;
            pose(tick,500+tick);
            float[] lowest={-100,-100,-100};
            float[] body={100,-100,100,-100};
            var v=new Vector3f();
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                int part=switch(path) {
                    case "/rig/leg_fr" -> 0;
                    case "/rig/leg_hr" -> 1;
                    default -> 2;
                };
                for(var face:cube.polygons) for(var point:face.vertices()) {
                    pose.pose().transformPosition(point.worldX(),point.worldY(),point.worldZ(),v);
                    lowest[part]=Math.max(lowest[part],v.y*16);
                    if(path.equals("/rig/body")) {
                        body[0]=Math.min(body[0],v.x);body[1]=Math.max(body[1],v.x);
                        body[2]=Math.min(body[2],v.z);body[3]=Math.max(body[3],v.z);
                    }
                }
            });
            assertEquals(24,lowest[0],.002,"front foot at "+tick);
            assertEquals(24,lowest[1],.002,"hind foot at "+tick);
            assertTrue(lowest[2]<=24.002,"other contact at "+tick);
            // The approved barrel centre stays one model pixel aft of the entity shadow centre.
            assertEquals(0,(body[0]+body[1])/2,.00001);
            assertEquals(1F/16,(body[2]+body[3])/2,.00001);
        }
    }

    @Test void peakRollKeepsTheOppositeKickAndBreathing() {
        pose(80,500);
        var rig=model.rig();
        float before=rig.getChild("leg_fl").xRot,breathing=rig.y;
        assertEquals(-22,Math.toDegrees(rig.zRot),.01);
        pose(80,507);
        assertNotEquals(before,rig.getChild("leg_fl").xRot,.01F);
        assertNotEquals(breathing,rig.y,.001F);
    }
}
