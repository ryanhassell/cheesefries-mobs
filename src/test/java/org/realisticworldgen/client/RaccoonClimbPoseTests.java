package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.RaccoonClimb;

import static org.junit.jupiter.api.Assertions.*;

class RaccoonClimbPoseTests {
    @Test void pawsPlantTailClearsAndHeadLeadsOnTheWayDown() {
        var root=RaccoonModel.createBodyLayer().bakeRoot();
        var model=new RaccoonModel(root);
        var state=new RaccoonRenderState();
        var point=new Vector3f();
        for(float start:new float[]{.48F,.78F}) for(int lag:new int[]{-2,0,3}) for(int frame=0;frame<=4*RaccoonClimb.END;frame++) {
            float tick=frame*.25F;
            float move=Math.clamp(tick-lag,0,RaccoonClimb.END);
            float height=(float)RaccoonClimb.height(move);
            state.climb=tick;
            state.y=65+height;
            state.barkGap=(float)RaccoonClimb.distance(start,move);
            model.setupAnim(state);
            float[] clearance={100,100,100,100};
            float[] top={-100,-100};
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    float wall=(state.barkGap+(tick<RaccoonClimb.TURN?point.z:-point.z))*16;
                    float floor=24+(height-point.y)*16;
                    clearance[0]=Math.min(clearance[0],wall);
                    clearance[1]=Math.min(clearance[1],floor);
                    if(path.startsWith("/fore_")) clearance[2]=Math.min(clearance[2],wall);
                    if(path.startsWith("/hind_")) clearance[3]=Math.min(clearance[3],wall);
                    if(path.equals("/head/muzzle")) top[0]=Math.max(top[0],floor);
                    if(path.equals("/hindquarter")) top[1]=Math.max(top[1],floor);
                }
            });
            assertTrue(clearance[0]>=-.001,"bark at "+tick);
            assertTrue(clearance[1]>=-.001,"floor at "+tick);
            if(move==0||move==RaccoonClimb.END) assertEquals(0,clearance[1],.001);
            if(move>=12&&move<=44) {
                assertEquals(0,clearance[2],.001);
                assertEquals(0,clearance[3],.001);
            }
            if(tick==16) assertTrue(top[0]>top[1]+4);
            if(tick==40) assertTrue(top[0]<top[1]-4);
        }
    }
}
