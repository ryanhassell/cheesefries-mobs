package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SlothSpanTests {
    // At the midpoint the underside of each branch is 0.91 blocks above the feet.
    // The old branch ends eight model pixels behind the hips' world origin, the next starts eight ahead.
    private static final float CEILING=24-.91F*16;

    @Test void eachLeadingHandCanSupportTheTransferWithBothFeetStillOnTheNearBranch() {
        var root=SlothRenderer.Model.layer().bakeRoot();
        var model=new SlothRenderer.Model(root);
        var s=new SlothRenderer.State();
        s.hang=s.reach=s.stretch=1;
        for(boolean right:new boolean[]{true,false}) {
            s.right=right;
            model.setupAnim(s);
            String lead=right?"hand_r":"hand_l";
            int[] contacts={0};
            root.visit(new PoseStack(),(pose,path,i,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                    assertTrue(p.y>=CEILING-.2F);
                    if(p.y>CEILING+.2F)continue;
                    if(p.z<-8&&path.endsWith(lead))contacts[0]|=1;
                    if(p.z>8&&path.endsWith("foot_r"))contacts[0]|=2;
                    if(p.z>8&&path.endsWith("foot_l"))contacts[0]|=4;
                }
            });
            assertEquals(7,contacts[0]);
        }
    }

    @Test void theGroundedPoseWinsEvenWhileTheReachIsFading() {
        var m=new SlothRenderer.Model(SlothRenderer.Model.layer().bakeRoot());
        var s=new SlothRenderer.State();
        s.landed=true;
        s.hang=.8F;
        s.reach=1;
        m.setupAnim(s);
        var normal=m.arm_r.xRot;
        float y=m.body.y;
        s.stretch=1;
        m.setupAnim(s);
        assertEquals(normal,m.arm_r.xRot);
        assertEquals(y,m.body.y);
    }
}
