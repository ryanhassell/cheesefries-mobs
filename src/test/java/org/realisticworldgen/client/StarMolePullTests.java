package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StarMolePullTests {
    @Test void bothPawsCloseWhileTheNoseReachesTheWorm() {
        var root=StarMoleRenderer.Model.layer().bakeRoot();
        var m=new StarMoleRenderer.Model(root);
        var s=new StarMoleRenderer.State();
        s.grounded=true;
        s.pull=1;
        var point=new Vector3f();
        for(int i=0;i<48;i++) {
            s.ageInTicks=i*.5F;
            m.setupAnim(s);
            assertTrue(m.scoop_r.yRot>.35F&&m.scoop_l.yRot<-.35F);
            float[] edges={-100,-100,-100};
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point).mul(16);
                    if(path.contains("scoop_")||path.contains("hind_"))edges[0]=Math.max(edges[0],point.y);
                    if(path.contains("star")) {
                        edges[1]=Math.max(edges[1],point.y);
                        // Renderer scale is 0.5, so 32 model units span one block.
                        edges[2]=Math.max(edges[2],-point.z/32);
                    }
                }
            });
            assertEquals(24,edges[0],.01);
            assertTrue(edges[1]>23.4F&&edges[1]<=24.01F);
            assertTrue(edges[2]>=.30F);
        }
    }

    @Test void chewingOrLeavingTheGroundReleasesBothPaws() {
        var m=new StarMoleRenderer.Model(StarMoleRenderer.Model.layer().bakeRoot());
        var s=new StarMoleRenderer.State();
        s.pull=1;
        s.grounded=true;
        m.setupAnim(s);
        for(boolean grounded:new boolean[]{true,false}) {
            s.grounded=grounded;
            s.chew=grounded;
            m.setupAnim(s);
            assertTrue(m.scoop_r.yRot<0&&m.scoop_l.yRot>0);
            assertEquals(m.scoop_r.getInitialPose().z(),m.scoop_r.z);
            assertEquals(m.scoop_l.getInitialPose().z(),m.scoop_l.z);
        }
    }
}
