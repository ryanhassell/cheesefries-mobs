package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.SnowshoeHare.State;

import static org.junit.jupiter.api.Assertions.*;

class HareBarkPoseTests {
    @Test void bothFeetStayFlatAndTheMuzzleCanNibbleWithoutCrossingTheBark() {
        var root=SnowshoeHareModel.createBodyLayer().bakeRoot();
        var model=new SnowshoeHareModel(root,false);
        var state=new SnowshoeHareRenderState();
        state.from=State.IDLE;
        state.state=State.BROWSE;
        var point=new Vector3f();
        for(int frame=0;frame<=80;frame++) {
            state.mix=Math.min(1,frame/20F);
            state.ageInTicks=frame*.25F;
            model.setupAnim(state);
            float[] low={-100,-100},reach={0};
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    assertTrue(point.y*16<=24.001,"below ground "+path);
                    assertTrue(-point.z<.245,"crossed bark "+path);
                    if(path.equals("/head")) reach[0]=Math.max(reach[0],-point.z);
                    if(path.endsWith("foot_l")) low[0]=Math.max(low[0],point.y*16);
                    if(path.endsWith("foot_r")) low[1]=Math.max(low[1],point.y*16);
                }
            });
            for(float y:low) assertEquals(24,y,.001);
            if(state.mix==1) assertTrue((.28-reach[0])*16<1.1,"snout too far from bark");
        }
    }
}
