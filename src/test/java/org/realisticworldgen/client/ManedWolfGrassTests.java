package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ManedWolfGrassTests {
    @Test void onlyTheEarsRiseAboveTwoBlocksOfGrass() {
        var root=ManedWolfRenderer.Model.layer().bakeRoot();
        var model=new ManedWolfRenderer.Model(root);
        var s=new ManedWolfRenderer.State();
        s.rise=1;
        for(float yaw:new float[]{-52,0,52})for(int t=0;t<64;t++) {
            s.yRot=yaw;
            s.ageInTicks=t;
            model.setupAnim(s);
            float[] high={0,0,0};
            root.visit(new PoseStack(),(pose,path,j,cube)->{
                int index=path.endsWith("/ear_r")?0:path.endsWith("/ear_l")?1:2;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
                    high[index]=Math.max(high[index],24-16*p.y);
                }
            });
            assertTrue(high[0]>33&&high[1]>33);
            assertTrue(high[2]<32);
        }
    }

    @Test void rearPawsStayPlantedOnTheRiseAndTheReturnToListening() {
        var root=ManedWolfRenderer.Model.layer().bakeRoot();
        var model=new ManedWolfRenderer.Model(root);
        var s=new ManedWolfRenderer.State();
        for(int i=0;i<=160;i++) {
            s.rise=1-Math.abs(i-80)/80F;
            s.crouch=i<=80?0:1-s.rise;
            s.ageInTicks=i*.1F;
            model.setupAnim(s);
            float[] bottom={0,0,0,0};
            root.visit(new PoseStack(),(pose,path,j,cube)->{
                int index=path.endsWith("/hock_r")?0:path.endsWith("/hock_l")?1:
                        path.endsWith("/shin_r")?2:path.endsWith("/shin_l")?3:-1;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
                    assertTrue(16*p.y<=24.025F,path);
                    if(index>=0)bottom[index]=Math.max(bottom[index],16*p.y);
                }
            });
            assertEquals(24,bottom[0],.025);
            assertEquals(24,bottom[1],.025);
            if(i==80)assertTrue(bottom[2]<20&&bottom[3]<20);
            if(i==0||i==160)assertEquals(24,Math.min(bottom[2],bottom[3]),.025);
        }
    }
}
