package org.realisticworldgen.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WhaleModel;
import org.realisticworldgen.client.WhaleRenderState;

import static org.junit.jupiter.api.Assertions.*;

class WhaleCalfClearanceTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void thePectoralsClearOneAnotherAcrossIndependentStrokePhases() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        var s=new WhaleRenderState();
        float[] reach=new float[2];
        for(int i=0;i<2;i++) {
            int animal=i;
            s.ageScale=i==0?1:.5F;
            s.effort=1;
            for(int t=0;t<32;t++)for(float turn:new float[]{-.35F,0,.35F}) {
                s.stroke=t*Mth.TWO_PI/32;
                s.turn=turn;
                model.setupAnim(s);
                root.visit(new PoseStack(),(matrix,path,index,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        float x=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).x;
                        reach[animal]=Math.max(reach[animal],Math.abs(x));
                    }
                });
            }
        }
        assertTrue(reach[0]>4&&reach[1]>2,"the full pectorals were measured");
        assertEquals(.5,reach[1]/reach[0],.001);
        assertTrue(WhaleCalfGoal.FLANK>reach[0]+reach[1]+.3,"combined reach "+(reach[0]+reach[1]));
    }
}
