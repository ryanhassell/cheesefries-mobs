package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GopherPlugPoseTests {
    private final PocketGopherModel model=new PocketGopherModel(PocketGopherModel.createBodyLayer().bakeRoot());
    private final PocketGopherRenderState state=new PocketGopherRenderState();

    private record Paw(float ground,float inner,float outer,float reach) {}

    private Paw paw(boolean left) {
        float[] bounds={100,100,0,0};
        String name=left?"/paw_l":"/paw_r";
        model.root().visit(new PoseStack(),(pose,path,i,cube)->{
            if(!path.endsWith(name))return;
            var p=new Vector3f();
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p).mul(16);
                float x=left?p.x:-p.x;
                bounds[0]=Math.min(bounds[0],24-p.y);
                bounds[1]=Math.min(bounds[1],x);
                bounds[2]=Math.max(bounds[2],x);
                bounds[3]=Math.max(bounds[3],-p.z);
            }
        });
        return new Paw(bounds[0],bounds[1],bounds[2],bounds[3]);
    }

    private Paw pose(int tick) {
        float back=Math.max(0,(tick-130)/30F);
        state.ageInTicks=tick;
        state.surface=1-back*back*(3-2*back);
        state.push=tick<130?(tick-120)/24F:0;
        state.retreat=back;
        state.plug=tick<140?Math.round((tick-120)*255/20F)/255F:0;
        model.setupAnim(state);
        return paw(true);
    }

    @Test void bothPawsSweepInAndPressOnTheOriginalSoil() {
        for(float own:new float[]{0,.35F,.66F,.9F}) {
            state.individual=own;
            var spread=pose(125);
            var press=pose(130);
            var other=paw(false);
            assertTrue(spread.outer-press.outer>.45F);
            assertTrue(spread.reach-press.reach>.8F);
            assertTrue(press.inner>.6F&&press.inner<1.1F);
            assertEquals(press.inner,other.inner,.01F);
            assertEquals(0,press.ground,.04F);
            assertEquals(0,other.ground,.04F);
            assertTrue(pose(134).ground>.8F);
        }
    }

    @Test void openingNeverCrossesPawsAndAReusedStateClearsTheStroke() {
        for(int age=120;age<=140;age++) {
            var left=pose(age);
            var right=paw(false);
            assertTrue(Math.min(left.inner,right.inner)>.6F);
            assertTrue(Math.min(left.ground,right.ground)>-.04F);
        }
        pose(130);
        PocketGopherRenderer.fill(state,1,.25F,0,.5F);
        assertEquals(0,state.plug);
        model.setupAnim(state);
        assertTrue(paw(true).reach>paw(false).reach);
        PocketGopherRenderer.fill(state,0,0,1,.5F);
        model.setupAnim(state);
        assertTrue(paw(true).ground<0&&paw(false).ground<0);
    }
}
