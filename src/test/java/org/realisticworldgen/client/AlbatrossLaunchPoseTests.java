package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AlbatrossLaunchPoseTests {
    private static double bottom(ModelPart body,ModelPart part) {
        var stack=new PoseStack();
        body.translateAndRotate(stack);
        double[] lowest={-10};
        part.visit(stack,(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                float y=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).y;
                lowest[0]=Math.max(lowest[0],y);
            }
        });
        return lowest[0];
    }

    @Test void oppositeFeetTouchTheSurfaceWhileBothWingsRecoverAboveIt() {
        var m=new AlbatrossRenderer.Model(AlbatrossRenderer.Model.layer().bakeRoot());
        for(int phase=0;phase<48;phase++) {
            var s=new AlbatrossRenderer.State();
            s.phase=phase*Mth.TWO_PI/48;
            boolean left=false,right=false;
            for(int t=1;t<=28;t++) {
                s.spread=Mth.approach(s.spread,1,.09F);
                s.flap=Mth.approach(s.flap,1,.13F);
                s.paddle=Mth.approach(s.paddle,t<=20?1:0,.16F);
                s.ageInTicks=t;
                m.setupAnim(s);
                double surface=1.5-.28;
                if(t<=20) {
                    assertTrue(bottom(m.body,m.wing_l)<surface);
                    assertTrue(bottom(m.body,m.wing_r)<surface);
                }
                if(t>=11&&t<=18) {
                    double l=bottom(m.body,m.foot_l),r=bottom(m.body,m.foot_r);
                    left|=l>=surface&&r<surface;
                    right|=r>=surface&&l<surface;
                }
            }
            assertTrue(left&&right,"no alternating contact at phase "+phase);
            assertEquals(0,s.paddle);
            assertEquals(-3*Mth.DEG_TO_RAD,m.foot_r.xRot,1e-5);
            assertEquals(-5*Mth.DEG_TO_RAD,m.foot_l.xRot,1e-5);
        }
    }
}
