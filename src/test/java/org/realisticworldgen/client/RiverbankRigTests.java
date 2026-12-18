package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RiverbankRigTests {
    // Use the actual baked positions, including deformation, before joint rotations.
    private static float[] extent(ModelPart part) {
        float[] box={100,-100,100,-100,100,-100};
        part.visit(new PoseStack(),(pose,path,i,cube)->{
            if(!path.isEmpty())return;
            for(var face:cube.polygons)for(var v:face.vertices()){
                float[] xyz={v.worldX()*16,v.worldY()*16,v.worldZ()*16};
                for(int k=0;k<3;k++){
                    box[2*k]=Math.min(box[2*k],xyz[k]);
                    box[2*k+1]=Math.max(box[2*k+1],xyz[k]);
                }
            }
        });
        return box;
    }

    @Test void otterElbowsAndAnklesStayInsideBothMeshes() {
        var body=RiverOtterModel.createBodyLayer().bakeRoot().getChild("body");
        for(int i=0;i<4;i++){
            var shoulder=body.getChild("limb"+i);
            var wrist=shoulder.getChild("shank"+i);
            var paw=wrist.getChild("pad"+i);
            var upper=extent(shoulder);
            var lower=extent(wrist);
            var sole=extent(paw);
            assertTrue(upper[3]>=wrist.y && lower[2]<0);
            assertTrue(lower[3]>paw.y && sole[2]<=0,"ankle "+i);
            assertTrue(sole[0]<0&&sole[1]>0&&sole[4]<0&&sole[5]>0);
            assertEquals(i<2?2.66F:3.8F,sole[5]-sole[4],.001F);
        }
    }

    @Test void compactBeaverFeetEnterTheCoatAndStandOnTheGround() {
        var model=new BeaverModel(BeaverModel.createBodyLayer().bakeRoot());
        for(int i=0;i<4;i++) {
            var paw=model.paws[i];
            var coat=extent(i<2?model.chest:model.body);
            var foot=extent(paw);
            assertEquals(24,model.body.y+paw.y+foot[3],.001);
            assertTrue(paw.y+foot[2]<coat[3]);
            assertTrue(paw.x+foot[0]>coat[0]&&paw.x+foot[1]<coat[1]);
            assertTrue(paw.z+foot[4]>coat[4]&&paw.z+foot[5]<coat[5]);
            assertEquals(i<2?3F:5F,foot[5]-foot[4],.001);
        }
    }

    @Test void websPushBackAndReturnFlatOnLand() {
        var root=RiverOtterModel.createBodyLayer().bakeRoot();
        var model=new RiverOtterModel(root);
        var s=new RiverOtterRenderState();
        var leg=root.getChild("body").getChild("limb2");
        var shank=leg.getChild("shank2");
        var foot=shank.getChild("pad2");
        model.setupAnim(s);
        float dry=foot.xRot;
        float least=100,most=-100;
        s.swim=1;
        for(int t=0;t<160;t++){
            s.ageInTicks=t;
            model.setupAnim(s);
            least=Math.min(least,foot.xRot);
            most=Math.max(most,foot.xRot);
        }
        assertTrue(most-least>.4F);
        s.swim=s.ageInTicks=0;
        model.setupAnim(s);
        assertEquals(dry,foot.xRot,.001F);
    }
}
