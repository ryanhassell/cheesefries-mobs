package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.GrassMouseForage;

import static org.junit.jupiter.api.Assertions.*;

class GrassMouseGrainPoseTests {
    private final GrassMouseRenderer.Model model=new GrassMouseRenderer.Model(GrassMouseRenderer.Model.layer().bakeRoot());
    private final GrassMouseRenderer.State state=new GrassMouseRenderer.State();

    @Test void theMouseDipsThenRaisesTheSeedsWithoutFloatingOrDiggingIntoTheFloor() {
        for(int sample=0;sample<4;sample++) {
            state.yRot=sample*24-36;
            state.phase=sample*1.57F;
            state.sniff=1;
            Vector3f previous=null;
            for(int i=0;i<=GrassMouseForage.END*4;i++) {
                float age=i*.25F;
                state.forage=age;
                state.ageInTicks=age+201;
                model.setupAnim(state);
                float[] bottom=new float[5];
                model.body.visit(new PoseStack(),(pose,path,index,cube)->{
                    int part=switch(path) {
                        case "/head/nose"->0;
                        case "/hind_l"->1;
                        case "/hind_r"->2;
                        case "/fore_r","/fore_l"->3;
                        default->4;
                    };
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                        bottom[part]=Math.max(bottom[part],p.y);
                        assertTrue(p.y<=24.005F,()->path+" at "+age);
                    }
                });
                assertEquals(24,bottom[1],.005);
                assertEquals(24,bottom[2],.005);
                if(age==GrassMouseForage.DIP) {
                    assertEquals(23.82F,bottom[0],.04F);
                    assertEquals(24,bottom[3],.005);
                }
                var pose=new PoseStack();
                model.body.translateAndRotate(pose);
                model.head.translateAndRotate(pose);
                var seed=GrassMouseRenderer.Model.SEEDS;
                var centre=pose.last().pose().transformPosition(new Vector3f(seed.x(),seed.y(),seed.z()).div(16)).mul(16);
                if(previous!=null)assertTrue(centre.distance(previous)<.45F,"jump at "+age);
                previous=centre;
                if(!GrassMouseForage.holding(age))continue;
                assertTrue(bottom[3]<23);
                assertTrue(centre.y<22.2F);
                for(int paw=0;paw<2;paw++) {
                    var grip=new PoseStack();
                    model.body.translateAndRotate(grip);
                    model.legs[paw].translateAndRotate(grip);
                    var at=grip.last().pose().invert().transformPosition(new Vector3f(centre).div(16)).mul(16);
                    assertTrue(Math.abs(at.x)<1&&at.y>0&&at.y<1.92F&&at.z>-2&&at.z<0,"grip at "+age);
                }
            }
        }
    }

    @Test void leavingCoverClearsTheGripAndRestoresTheRunningPose() {
        state.forage=20;
        model.setupAnim(state);
        assertTrue(model.legs[0].x<1);
        state.forage=-1;
        state.walkAnimationSpeed=1;
        state.walkAnimationPos=.6F;
        model.setupAnim(state);
        assertEquals(1.23F,model.legs[0].x,.001);
        assertEquals(-1.23F,model.legs[1].x,.001);
        assertEquals(-2,model.legs[0].z,.001);
        assertEquals(0,model.body.xRot,.001);
    }
}
