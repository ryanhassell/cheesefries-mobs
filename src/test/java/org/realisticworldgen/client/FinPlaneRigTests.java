package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FinPlaneRigTests {
    // Test baked faces so a zero-size box with a nonzero deformation cannot pass.
    static void flat(ModelPart part,int axis,int panels) {
        int[] sides={0,0};
        float[] plane={Float.NaN};
        part.visit(new PoseStack(),(pose,path,i,cube)->{

            for(var face:cube.polygons) {
                var vertices=face.vertices();
                var a=vertices[0];
                var b=vertices[1];
                var d=vertices[3];
                var ab=new Vector3f(b.worldX()-a.worldX(),b.worldY()-a.worldY(),b.worldZ()-a.worldZ());
                var ad=new Vector3f(d.worldX()-a.worldX(),d.worldY()-a.worldY(),d.worldZ()-a.worldZ());
                float winding=ab.cross(ad).get(axis);
                if(winding!=0)sides[winding>0?1:0]++;
                for(var v:vertices) {
                    float at=axis==0?v.worldX():v.worldY();
                    if(Float.isNaN(plane[0]))plane[0]=at;
                    assertEquals(plane[0],at,.000001F);
                }
            }
        });
        assertArrayEquals(new int[]{panels,panels},sides);
    }
    @Test void orcaFlukesStayFlat() {
        var body=OrcaModel.createBodyLayer().bakeRoot().getChild("body");
        var stock=body.getChild("mid").getChild("tail").getChild("stock");
        flat(stock.getChild("fluke_right"),1,1);
        flat(stock.getChild("fluke_left"),1,1);
    }
    @Test void mantaTipsAreFlatOnBothRigs() {
        for(boolean pup:new boolean[]{true,false}) {
            var core=(pup?MantaRayModel.createPupLayer():MantaRayModel.createBodyLayer()).bakeRoot().getChild("core");
            for(var side:new String[]{"_l","_r"}) {
                var wing=core.getChild("wing"+side);
                flat(wing.getChild("wing_mid"+side).getChild("tip"+side),1,pup?1:2);
            }
        }
    }
}
