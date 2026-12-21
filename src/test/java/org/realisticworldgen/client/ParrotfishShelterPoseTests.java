package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ParrotfishShelterPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void pitchFollowsTheGlideAndTheSleepingTailSettlesWithoutClipping() {
        var root=ParrotfishRenderer.Model.layer().bakeRoot();
        var model=new ParrotfishRenderer.Model(root);
        var s=new ParrotfishRenderer.State();
        for(int tick=0;tick<32;tick++) {
            s.ageInTicks=tick;
            for(float glide:new float[]{1,-1,0}) {
                s.rest=false;
                s.glide=glide;
                model.setupAnim(s);
                assertEquals(16*glide,Math.toDegrees(model.body.xRot),.001);
                assertEquals((-16*.4*glide+2),Math.toDegrees(model.wrist.xRot),.001);
                s.rest=true;
                model.setupAnim(s);
                assertTrue(Math.abs(model.fork.yRot)<.061);
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        assertTrue(Math.abs(p.x)<.45,path);
                        assertTrue(p.y<=1.74F,path+" below the bed");
                    }
                });
            }
        }
    }

    @Test void leavingShelterOrAnUnfinishedBiteRestoresTheSwimmingStroke() {
        var model=new ParrotfishRenderer.Model(ParrotfishRenderer.Model.layer().bakeRoot());
        for(boolean asleep:new boolean[]{true,false}) {
            var state=new ParrotfishRenderer.State();
            state.rest=asleep;
            state.bite=asleep?0:1;
            model.setupAnim(state);
            float start=model.fork.yRot;
            state.rest=false;
            float sweep=0;
            for(int i=1;i<=10;i++) {
                state.ageInTicks=i;
                state.bite=Math.max(0,state.bite-.12F);
                model.setupAnim(state);
                sweep=Math.max(sweep,Math.abs(model.fork.yRot-start));
            }
            assertEquals(0,model.body.xRot,.001);
            assertTrue(sweep>.40F);
        }
    }
}
