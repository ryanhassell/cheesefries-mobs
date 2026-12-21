package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Lungfish;
import static org.junit.jupiter.api.Assertions.*;

class LungfishOpeningPoseTests {
    @Test void gulpClearsWaterWithoutLiftingTheTailThroughThePad() {
        var fish=new LungfishRenderer.Model(LungfishRenderer.Model.layer().bakeRoot());
        var s=new LungfishRenderer.State();
        s.pitch=1;
        s.gape=1;
        for(int i=0;i<80;i++) {
            s.ageInTicks=i;
            s.walkAnimationSpeed=i%2;
            fish.setupAnim(s);
            double[] mouth={-1};
            fish.body.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
                    double y=Lungfish.PAD_BREATH_HEIGHT+1.5-p.y;
                    // At most .03 block of final approach remains when the gulp starts.
                    if(p.z>.47)assertTrue(y<1);
                    if(p.z<-.52&&path.endsWith("head"))mouth[0]=Math.max(mouth[0],y);
                    if(y>=1)assertTrue(Math.abs(p.x)<.47&&p.z> -1.47);
                }
            });
            assertTrue(mouth[0]-.03>8./9);
        }
    }
}
