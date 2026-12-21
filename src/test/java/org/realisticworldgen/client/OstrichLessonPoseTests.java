package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Ostrich;
import static org.junit.jupiter.api.Assertions.*;

class OstrichLessonPoseTests {
    @Test void theChickReachesItsOwnPatchDuringOnePeck() {
        var root=OstrichModel.createChickLayer().bakeRoot();
        var model=new OstrichModel(root,true);
        var s=new OstrichRenderState();
        s.isBaby=true;
        s.work=Ostrich.Work.PECK;
        var stack=new PoseStack();
        var p=new Vector3f();
        for(int offset=0;offset<4;offset++) {
            s.individual=offset*.25F;
            float[] reach={1,-1};
            for(int frame=0;frame<60;frame++) {
                s.ageInTicks=frame*.5F;
                model.setupAnim(s);
                root.visit(stack,(matrix,path,i,cube)->{
                    if(!path.endsWith("/bill"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                        assertTrue(p.y<=1.5002F);
                        if(p.y>=1.49F) {
                            assertTrue(Math.hypot(p.x,p.z+.35)<.08,"outside the checked patch");
                            reach[0]=Math.min(reach[0],-p.z);
                            reach[1]=Math.max(reach[1],-p.z);
                        }
                    }
                });
            }
            assertTrue(reach[0]>.31F&&reach[0]<.33F);
            assertTrue(reach[1]>.37F&&reach[1]<.39F);
        }
    }
}
