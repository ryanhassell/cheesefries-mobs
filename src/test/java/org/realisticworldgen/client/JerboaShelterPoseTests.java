package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JerboaShelterPoseTests {
    @Test void bothGlancesKeepTheFeetPlantedAndEarsBelowTheRoof() {
        var m=new JerboaRenderer.Model(JerboaRenderer.Model.layer().bakeRoot());
        var s=new JerboaRenderer.State();
        var stack=new PoseStack();
        var v=new Vector3f();
        s.grounded=true;
        for(int i=0;i<=72;i++)for(int turn:new int[]{-1,1}) {
            s.ageInTicks=i*.5F;
            s.yRot=28*turn;
            s.xRot=i<48?-12:7;
            m.setupAnim(s);
            assertEquals(turn*28*Math.PI/180,m.head.yRot,.001);
            float[] feet={0,0};
            m.root().visit(stack,(matrix,path,index,box)->{
                for(var face:box.polygons)for(var vertex:face.vertices()) {
                    matrix.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),v);
                    assertTrue(v.y>=.5F&&v.y<=1.5001F,"roof or floor "+path);
                    if(path.endsWith("/foot_r"))feet[0]=Math.max(feet[0],v.y);
                    if(path.endsWith("/foot_l"))feet[1]=Math.max(feet[1],v.y);
                }
            });
            assertEquals(1.5F,feet[0],.001F);
            assertEquals(1.5F,feet[1],.001F);
        }
    }
}
