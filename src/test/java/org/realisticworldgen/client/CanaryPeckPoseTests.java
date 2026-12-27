package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CanaryPeckPoseTests {
    // Lowest corners in native model units, including the thin toe planes.
    private static float[] bottoms(ModelPart root) {
        var low=new float[6];
        var p=new Vector3f();
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            int part=path.endsWith("/foot_right")?0:path.endsWith("/foot_left")?1:
                    path.endsWith("/toes_right")?2:path.endsWith("/toes_left")?3:
                    path.endsWith("/bill_upper")&&index==1?4:5;
            for(var face:cube.polygons)for(var v:face.vertices()){
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                low[part]=Math.max(low[part],16*p.y);
            }
        });
        return low;
    }

    private void checkPeck(boolean young) {
        var root=(young?CanaryModel.createChickLayer():CanaryModel.createBodyLayer()).bakeRoot();
        var model=new CanaryModel(root,young);
        var s=new CanaryRenderState();
        s.isBaby=young;
        for(float own:new float[]{0,.22F,.56F,.81F}){
            s.individual=own;
            for(int i=0;i<=72;i++){
                s.ageInTicks=93+i/6F;
                s.peck=1-Math.abs(i-36)/36F;
                model.setupAnim(s);
                var y=bottoms(root);
                assertEquals(24F,y[0],.05F);
                assertEquals(24F,y[1],.05F);
                // Idle roll can lower one outside toe corner by .017 before a dip.
                float edge=s.peck<.3F?24.02F:24F;
                assertTrue(y[2]<=edge&&y[3]<=edge);
                assertTrue(y[4]<=24F&&y[5]<23.96F);
                if(i==36) {
                    assertEquals(24F,y[4],.025F);
                    assertEquals(24F,y[2],.065F);
                    assertEquals(24F,y[3],.065F);
                }
            }
        }
    }

    @Test void teachingAdultPlantsFeetWithoutBuryingBreast() {checkPeck(false);}
    @Test void copyingChickTouchesWithBillBeforeChin() {checkPeck(true);}
}
