package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FinPlaneTests {
    // Test baked faces so a zero-size box with a nonzero deformation cannot pass.
    static void flat(ModelPart part,int axis) {
        int[] sides={0,0};
        part.visit(new PoseStack(),(pose,path,i,cube)->{
            float coordinate=Float.NaN;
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
                    if(Float.isNaN(coordinate))coordinate=at;
                    assertEquals(coordinate,at,.000001F);
                }
            }
        });
        assertArrayEquals(new int[]{1,1},sides);
    }
    @Test void pectoralFinsAreTwoSidedSheets() {
        var catfish=CatfishModel.createBodyLayer().bakeRoot().getChild("body_front");
        flat(catfish.getChild("pectoral_left"),1);
        flat(catfish.getChild("pectoral_right"),1);
        for(var layer:new net.minecraft.client.model.geom.builders.LayerDefinition[]{
                SturgeonModel.createBodyLayer(),ReefSharkModel.createBodyLayer(),ReefSharkModel.createPupLayer()}) {
            var body=layer.bakeRoot().getChild("body_front");
            flat(body.getChild("pectoral_l"),1);
            flat(body.getChild("pectoral_r"),1);
        }
    }
    @Test void whaleSharkFinsStayFlatAtBothSizes() {
        for(boolean pup:new boolean[]{false,true}) {
            var body=WhaleSharkModel.layer(pup).bakeRoot().getChild("body");
            flat(body.getChild("port"),1);
            flat(body.getChild("starboard"),1);
            flat(body.getChild("dorsal"),0);
            flat(body.getChild("stock").getChild("caudal"),0);
        }
    }
}
