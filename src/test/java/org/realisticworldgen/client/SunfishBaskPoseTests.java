package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SunfishBaskPoseTests {
    @Test void uprightSwimAndPartialRollFitTheirRespectiveWaterChecks() {
        var model=new SunfishRenderer.Model(SunfishRenderer.Model.layer().bakeRoot());
        var state=new SunfishRenderer.State();
        for(int tick=0;tick<180;tick++) {
            state.ageInTicks=tick;
            state.roll=tick<60?0:Math.min(1,(tick%60)*.03F);
            model.setupAnim(state);
            model.body.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    double radius=Math.hypot(p.x,p.z);
                    double height=1.501-p.y;
                    assertTrue(radius<(state.roll==0?1.32:1.6),()->path+" span "+radius);
                    assertTrue(height>-.90&&height<2.30,()->path+" height "+height);
                    if(state.roll>0)assertTrue(height-1.06-.18>=-2&&height-1.06+.18<2,
                            ()->path+" roll "+height);
                }
            });
        }
    }
}
