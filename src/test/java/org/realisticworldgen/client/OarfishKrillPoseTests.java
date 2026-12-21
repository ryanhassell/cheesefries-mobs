package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OarfishKrillPoseTests {
    @Test void mouthTracksTheCloudAndWholeRibbonFitsTheSwimCheck() {
        var root=OarfishRenderer.Model.layer().bakeRoot();
        var model=new OarfishRenderer.Model(root);
        var state=new OarfishRenderer.State();
        state.hang=1;
        double[] bound={0,0,0};
        for(int i=0;i<320;i++) {
            state.ageInTicks=i;
            state.phase=i*.019F;
            model.setupAnim(state);
            var neck=new PoseStack();
            model.front.translateAndRotate(neck);
            model.head.translateAndRotate(neck);
            var nose=neck.last().pose().transformPosition(0,0,-9F/16,new Vector3f());
            assertEquals(3,1.5-nose.y,.08);
            assertTrue(Math.hypot(nose.x,nose.z)<.35);
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    bound[0]=Math.max(bound[0],Math.hypot(p.x,p.z));
                    bound[1]=Math.min(bound[1],1.5-p.y);
                    bound[2]=Math.max(bound[2],1.5-p.y);
                }
            });
        }
        // Reserve .14 for the next bounded movement, regardless of yaw.
        assertTrue(bound[0]+.14<=1.5&&bound[1]-.14>=-2.45&&bound[2]+.14<=3.45,
                ()->java.util.Arrays.toString(bound));
    }
}
