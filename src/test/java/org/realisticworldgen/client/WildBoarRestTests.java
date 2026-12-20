package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WildBoarRenderState.Pose;
import org.realisticworldgen.client.mob.Gait;

import static org.junit.jupiter.api.Assertions.*;

class WildBoarRestTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static WildBoarModel model(boolean young) {
        return new WildBoarModel((young?WildBoarModel.createPigletLayer():WildBoarModel.createAdultLayer()).bakeRoot());
    }

    @Test void foldedHoovesStayGroundedWithHipsInsideTheBodyBothWays() {
        for(boolean young:new boolean[]{true,false}) {
            var model=model(young);
            var s=new WildBoarRenderState();
            s.isBaby=young;
            s.male=!young;
            for(boolean rising:new boolean[]{false,true}) for(int step=0;step<=12;step++) {
                s.from=rising?Pose.SLEEP:Pose.IDLE;
                s.pose=rising?Pose.IDLE:Pose.SLEEP;
                s.blend=(rising?12-step:step)/12F;
                s.ageInTicks=step*.5F;
                model.setupAnim(s);
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    float bottom=bottom(pose,cube);
                    String frame=path+" piglet="+young+" rising="+rising+" blend="+s.blend;
                    assertTrue(bottom<=Gait.GROUND+.001F,frame+" bottom="+bottom);
                    if(path.startsWith("/leg_")) assertEquals(Gait.GROUND,bottom,.001F,frame);
                });
                for(var leg:new String[]{"leg_fl","leg_fr","leg_hl","leg_hr"}) {
                    var body=model.root().getChild(leg.startsWith("leg_f")?"forebody":"hindquarter");
                    assertHipInside(body,model.root().getChild(leg));
                }
            }
        }
    }

    private static float bottom(PoseStack.Pose pose,ModelPart.Cube cube) {
        float max=Float.NEGATIVE_INFINITY;
        for(var face:cube.polygons) for(var v:face.vertices()) {
            var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
            max=Math.max(max,p.y*16F);
        }
        return max;
    }

    private static void assertHipInside(ModelPart torso,ModelPart leg) {
        torso.visit(new PoseStack(),(pose,path,index,cube)->{
            if(!path.isEmpty()) return;
            var pivot=new Vector3f(leg.x,leg.y,leg.z).div(16F);
            new org.joml.Matrix4f(pose.pose()).invert().transformPosition(pivot).mul(16F);
            assertTrue(pivot.x>cube.minX&&pivot.x<cube.maxX&&pivot.y>cube.minY&&pivot.y<cube.maxY
                    &&pivot.z>cube.minZ&&pivot.z<cube.maxZ,"loose hip "+pivot);
        });
    }

    @Test void breathingLeavesTheBellyAndSnoutAboveTheFloor() {
        for(boolean young:new boolean[]{false,true}) {
            var model=model(young);
            var s=new WildBoarRenderState();
            s.isBaby=young;
            s.from=s.pose=Pose.SLEEP;
            for(float individual:new float[]{.25F,.75F}) {
                s.individual=individual;
                model.setupAnim(s);
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    if(path.equals("/forebody")||path.equals("/skull/snout")) {
                        float clearance=Gait.GROUND-bottom(pose,cube);
                        assertTrue(clearance>=0&&clearance<.7F,path+" piglet="+young+" clearance="+clearance);
                    }
                });
            }
        }
    }
}
