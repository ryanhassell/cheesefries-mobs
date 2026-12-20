package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.LionRenderState.Pose.*;

class LionRestTests {
    @Test void sleepingLionessesRestTheirChinOnTheGround() {check(false,false);}
    @Test void sleepingCubsKeepTheirCheeksAboveGroundThroughEachBreath() {check(true,false);}
    @Test void lyingMalesKeepManeAndJawClearAndRecoverTheStandingMane() {check(false,true);}

    private static void check(boolean cub,boolean male) {
        var root=(cub?LionModel.cub():male?LionModel.male():LionModel.lioness()).bakeRoot();
        var model=new LionModel(root,cub);
        var state=new LionRenderState();
        state.isBaby=cub;
        state.male=male;
        for(var pose:new LionRenderState.Pose[]{REST,SLEEP}) {
            state.pose=pose;
            for(int i=0;i<32;i++) {
                state.phase=i/32F;
                model.setupAnim(state);
                var point=new Vector3f();
                float[] lowest={-100,-100};
                root.visit(new PoseStack(),(matrix,path,index,cube)->{
                    boolean chin=path.endsWith(cub?"/muzzle":"/jaw");
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point).mul(16);
                        lowest[0]=Math.max(lowest[0],point.y);
                        if(chin) lowest[1]=Math.max(lowest[1],point.y);
                    }
                });
                assertEquals(24F,lowest[0],.02F,"body or mane below ground in "+pose);
                if(pose==SLEEP) assertEquals(24F,lowest[1],.40F,"chin must rest near the ground");
                else assertTrue(lowest[1]<23,"resting lion should hold its head up");
            }
        }
        if(male) {
            state.pose=IDLE;
            model.setupAnim(state);
            var chest=root.getChild("chest");
            var cape=chest.getChild("cape");
            var collar=chest.getChild("neck").getChild("collar");
            assertEquals(1.08F,cape.yScale);
            assertEquals(1.15F,collar.yScale);
            assertEquals(0F,cape.y,.0001F);
            assertEquals(0F,collar.y,.0001F);
        }
    }
}
