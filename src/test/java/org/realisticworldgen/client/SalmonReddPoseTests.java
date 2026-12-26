package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.animal.fish.SalmonModel;
import net.minecraft.client.renderer.entity.state.SalmonRenderState;
import net.minecraft.world.entity.animal.fish.Salmon;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SalmonReddPoseTests {
    // Plain JVM tests have no Fabric mixins.
    static class Frame extends SalmonRenderState implements FabricRenderState {
        private Object value;
        @Override @SuppressWarnings("unchecked")
        public <T> T getData(RenderStateDataKey<T> key) {return (T)value;}
        @Override public <T> void setData(RenderStateDataKey<T> key,T data) {value=data;}
    }

    @Test void noBeatOnOrdinarySwimmersDryFishOrInterruptedGuard() {
        var frame=new Frame();
        frame.isInWater=true;
        assertTrue(SalmonReddPose.sample(frame,9,0));
        var pose=new PoseStack();
        SalmonReddPose.rotate(frame,pose);
        assertTrue(Math.abs(pose.last().pose().m10())>.70F);
        assertFalse(SalmonReddPose.sample(frame,-1,.5F));
        var next=new PoseStack();
        SalmonReddPose.rotate(frame,next);
        assertEquals(new Matrix4f(),next.last().pose());
        assertTrue(SalmonReddPose.sample(frame,17,.9F));
        assertFalse(SalmonReddPose.sample(frame,18,0));
        frame.isInWater=false;
        assertFalse(SalmonReddPose.sample(frame,8,0));
        frame.isInWater=true;
        frame.hasRedOverlay=true;
        assertFalse(SalmonReddPose.sample(frame,8,0));
        frame.hasRedOverlay=false;
        frame.deathTime=1;
        assertFalse(SalmonReddPose.sample(frame,8,0));
    }

    @Test void cancelledAndFinishedBeatsStillSuppressStaleCuts() {
        var frame=new Frame();
        frame.isInWater=true;
        var beat=new SalmonReddPose.Beat(103);
        assertTrue(SalmonReddPose.sample(frame,beat.age(120),.5F));
        assertFalse(SalmonReddPose.sample(frame,beat.age(121),0));
        assertFalse(beat.expired(128));
        beat.cancel();
        assertEquals(-1,beat.age(111));
        assertFalse(beat.expired(142));
        assertTrue(beat.expired(143));
        assertTrue(beat.expired(102));
    }

    @Test void twoSweepsFinishBeforeTheFirstGuardCheck() {
        assertTrue(SalmonReddPose.TICKS<20);
        for(var size:Salmon.Variant.values()) {
            var layer=SalmonModel.createBodyLayer();
            var root=(switch(size) {
                case SMALL->layer.apply(SalmonModel.SMALL_TRANSFORMER);
                case MEDIUM->layer;
                case LARGE->layer.apply(SalmonModel.LARGE_TRANSFORMER);
            }).bakeRoot();
            var model=new SalmonModel(root);
            var state=new SalmonRenderState();
            state.variant=size;
            state.isInWater=true;
            float scale=root.xScale;
            int changes=0,last=0;
            float peak=0,roll=0;
            for(int i=0;i<=SalmonReddPose.TICKS*4;i++) {
                state.ageInTicks=103+i*.25F;
                model.setupAnim(state);
                float phase=(i*.25F)/SalmonReddPose.TICKS;
                var pose=new PoseStack();
                SalmonReddPose.beat(pose,size,phase);
                var delta=pose.last().pose();
                if(phase==0||phase==1) assertEquals(new Matrix4f(),delta);
                roll=Math.max(roll,Math.abs(delta.m10()));
                var tail=delta.transformPosition(0,.25F*scale,.75F*scale,new Vector3f());
                peak=Math.max(peak,Math.abs(tail.x)/scale);
                if(Math.abs(tail.x)>.001F*scale) {
                    int sign=tail.x>0?1:-1;
                    if(last!=0&&sign!=last) changes++;
                    last=sign;
                }
                // Same model-space transform as LivingEntityRenderer after setupRotations.
                pose.scale(-1,-1,1);
                pose.translate(0,-1.501F,0);
                root.visit(pose,(part,path,index,cube)->{
                    for(int corner=0;corner<8;corner++) {
                        float x=(corner&1)==0?cube.minX:cube.maxX;
                        float y=(corner&2)==0?cube.minY:cube.maxY;
                        float z=(corner&4)==0?cube.minZ:cube.maxZ;
                        var p=part.pose().transformPosition(x/16,y/16,z/16,new Vector3f());
                        assertTrue(p.y>=0,()->size+" "+path+" below bed at "+phase+" "+p);
                    }
                });
            }
            assertEquals(3,changes);
            assertTrue(peak>.15F&&peak<.24F);
            assertTrue(roll>.70F&&roll<.78F);
        }
    }
}
