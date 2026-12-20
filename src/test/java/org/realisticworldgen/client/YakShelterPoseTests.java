package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class YakShelterPoseTests {
    private final YakRenderer.Model model=new YakRenderer.Model(YakRenderer.Model.layer().bakeRoot());
    private final YakRenderer.State state=new YakRenderer.State();

    private record Bounds(float muzzleX,float muzzleHeight,float shoulder,float flank,float floor) {}

    private Bounds measure(boolean calf,float side,float blend) {
        state.grounded=true;
        state.isBaby=calf;
        state.ageScale=calf?.45F:1;
        state.shelterSide=side*blend;
        model.setupAnim(state);
        float[] edge={2,-2,2,0,0,2};
        var point=new Vector3f();
        model.root().visit(new PoseStack(),(pose,path,index,cube)->{
            if(path.endsWith("pad")||path.contains("bag_")
                    ||calf&&(path.contains("base_")||path.contains("fringe_")))return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                // At body yaw zero the renderer's half-turn and negative X scale cancel.
                float x=point.x*side*state.ageScale;
                float height=(1.5F-point.y)*state.ageScale;
                if(path.endsWith("/muzzle")) {
                    edge[0]=Math.min(edge[0],x);
                    edge[1]=Math.max(edge[1],x);
                    edge[2]=Math.min(edge[2],height);
                }
                if(path.equals("/body"))edge[3]=Math.max(edge[3],height);
                edge[4]=Math.max(edge[4],x);
                edge[5]=Math.min(edge[5],height);
            }
        });
        return new Bounds((edge[0]+edge[1])/2,edge[2],edge[3],edge[4],edge[5]);
    }

    @Test void cowStaysUpAsCalfFoldsOnEitherSide() {
        for(int side:new int[]{-1,1})for(int phase:new int[]{0,17,50}) {
            state.ageInTicks=phase;
            var standing=measure(true,-side,0);
            for(int i=0;i<=20;i++) {
                var cow=measure(false,side,i*.05F);
                var calf=measure(true,-side,i*.05F);
                assertEquals(0,cow.floor,.0001);
                assertEquals(0,calf.floor,.0001);
                assertTrue(cow.muzzleHeight>.1F&&calf.muzzleHeight>.01F);
                assertTrue(cow.flank+calf.flank<1.25F,"allow .05 blocks of drift each at minimum spacing");
                assertEquals(1.5F,cow.shoulder,.001);
                assertTrue(Math.abs(standing.shoulder-calf.shoulder)<.025F);
                standing=calf;
                if(i==20) {
                    assertTrue(calf.shoulder<.55F);
                    assertTrue(cow.muzzleX>.1F&&calf.muzzleX>.1F,"turn toward each other");
                }
            }
        }
    }

    @Test void runningOverridesTheResidualFoldAndTheSharedModelResets() {
        state.walkAnimationPos=2.3F;
        state.walkAnimationSpeed=.8F;
        var expected=measure(true,-1,0);
        assertEquals(expected,measure(true,-1,1));
        state.walkAnimationSpeed=0;
        measure(true,1,1);
        state.packed=true;
        measure(false,1,0);
        assertTrue(model.bag_l.visible&&model.base_r.visible);
        assertEquals(0,model.head.yRot,.001);
        assertEquals(0,model.hind.xRot,.001);
    }
}
