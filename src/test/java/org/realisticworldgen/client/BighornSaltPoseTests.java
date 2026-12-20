package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BighornSaltPoseTests {
    @Test void bracesOnFourHoovesWhileTheMuzzleReachesTheSalt() {
        var model=new BighornRenderer.Model(BighornRenderer.Model.layer().bakeRoot());
        var s=new BighornRenderer.State();
        var stack=new PoseStack();
        for(int sex=0;sex<2;sex++)for(int surface=0;surface<2;surface++) {
            s.ram=sex==1;
            s.layered=surface==1;
            float rise=s.layered?2:0;
            float high=100,low=-100;
            for(int t=0;t<360;t++) {
                s.ageInTicks=t;
                s.lick=t<50?t/50F:t<310?1:(360-t)/50F;
                model.setupAnim(s);
                float[] bottom={-100,-100,-100,-100,-100};
                model.body.visit(stack,(pose,path,i,cube)->{
                    int part=switch(path) {
                        case "/front_l" -> 0;
                        case "/front_r" -> 1;
                        case "/back_l" -> 2;
                        case "/back_r" -> 3;
                        case "/neck/head/muzzle" -> 4;
                        default -> -1;
                    };
                    for(var side:cube.polygons)for(var v:side.vertices()){
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                        assertTrue(p.y<=24.001F);
                        if(part>=0)bottom[part]=Math.max(bottom[part],p.y);
                    }
                });
                for(int foot=0;foot<4;foot++)assertEquals(24,bottom[foot],.001);
                if(s.lick==1) {
                    assertTrue(bottom[4]+rise>23.55F&&bottom[4]+rise<24);
                    high=Math.min(high,bottom[4]+rise);
                    low=Math.max(low,bottom[4]+rise);
                }
            }
            assertTrue(low>23.9F&&low-high>.2F);
        }
    }
}
