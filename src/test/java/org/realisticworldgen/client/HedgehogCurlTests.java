package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HedgehogCurlTests {
    @Test void quillsCoverTheNoseUntilTheHedgehogPeeks() {
        var root=HedgehogModel.createBodyLayer().bakeRoot();
        var model=new HedgehogModel(root);
        var state=new HedgehogRenderState();
        for(int tick=0;tick<120;tick++) {
            state.ageInTicks=tick;
            state.individual=tick/120F;
            for(int pose=0;pose<3;pose++) {
                state.ball=pose==0?0F:pose==1?1F:.9F;
                state.peek=pose==2?1F:0F;
                model.setupAnim(state);
                float[] front={999,999},floor={-999};
                root.visit(new PoseStack(),(matrix,path,index,cube)->{
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        if(path.endsWith("/snout"))front[0]=Math.min(front[0],p.z*16);
                        if(path.endsWith("/hood"))front[1]=Math.min(front[1],p.z*16);
                        floor[0]=Math.max(floor[0],p.y*16-24);
                    }
                });
                assertTrue(Math.abs(floor[0])<.25,"floor "+floor[0]+" pose "+pose+" tick "+tick);
                float inset=front[0]-front[1];
                if(pose==1)assertTrue(inset>.3F,"nose outside the closed ball");
                else assertTrue(inset<-.4F,"nose hidden at "+pose);
            }
        }
    }
}
