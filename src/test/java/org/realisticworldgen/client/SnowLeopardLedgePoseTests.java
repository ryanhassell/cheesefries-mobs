package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.SnowLeopardRenderState.Pose;
import org.realisticworldgen.fabric.fauna.SnowLeopard;

import static org.junit.jupiter.api.Assertions.*;

class SnowLeopardLedgePoseTests {
    private static List<Vector3f> draw(SnowLeopardModel model,SnowLeopardRenderState state,Pose pose) {
        state.pose=pose;
        model.setupAnim(state);
        var points=new ArrayList<Vector3f>();
        model.root().visit(new PoseStack(),(matrix,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices())
                points.add(matrix.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16));
        });
        return points;
    }

    private void transition(Pose from,Pose to,int duration,float bound) {
        for(boolean cub:new boolean[]{false,true}) {
            var root=(cub?SnowLeopardModel.createCubLayer():SnowLeopardModel.createBodyLayer()).bakeRoot();
            var model=new SnowLeopardModel(root,cub);
            var s=new SnowLeopardRenderState();
            s.isBaby=cub;
            s.ageInTicks=80;
            var previous=draw(model,s,from);
            var first=previous;
            for(int i=0;i<=duration*4;i++) {
                s.ageInTicks=80+i*.25F;
                int tick=i/4+1;
                s.ledge(to==Pose.REST?tick:81,to==Pose.SLEEP?tick:0,i%4*.25F);
                var now=draw(model,s,to);
                for(int j=0;j<now.size();j++) {
                    assertTrue(now.get(j).y<=24.001F,"part through ledge");
                    assertTrue(now.get(j).distance(previous.get(j))<bound,"pose jump");
                }
                previous=now;
            }
            assertNotEquals(first,previous);
            s.ledge(100,100,0);
            assertEquals(previous,draw(model,s,to),"must reach the settled pose");
        }
    }

    @Test void foldsOntoTheLedge() {
        transition(Pose.IDLE,Pose.REST,SnowLeopard.LIE_TICKS,1F);
    }

    @Test void lowersChinAndCoilsTail() {
        transition(Pose.REST,Pose.SLEEP,SnowLeopard.DOZE_TICKS,.1F);
    }
}
