package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Moose;
import org.realisticworldgen.fabric.fauna.Moose.Work;
import org.realisticworldgen.fabric.fauna.MooseRack;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.Moose.Work.*;

class MooseShoreTests {
    private static final class Frame {
        final ModelPart root;
        final MooseModel model;
        final MooseRenderState state=new MooseRenderState();
        final Moose.Shore shore=new Moose.Shore();

        Frame(boolean calf) {
            root=(calf?MooseModel.createCalfLayer():MooseModel.createBodyLayer()).bakeRoot();
            model=new MooseModel(root);
            state.ageInTicks=124;
            state.walkAnimationPos=calf?39:13;
            state.isBaby=calf;
            state.male=!calf;
            state.rack=calf?MooseRack.NONE:MooseRack.VELVET;
        }

        // Hold the clock still to measure only the change of pose.
        float[] draw(Work mode,float speed,float feed,float partial) {
            state.walkAnimationSpeed=speed;
            state.pose=MooseRenderState.poseOf(mode,speed);
            state.feed=feed;
            state.shore(partial<0?null:shore,partial);
            model.setupAnim(state);
            var p=new Vector3f();
            var points=new float[root.getAllParts().size()*72];
            int[] i={0};
            root.visit(new PoseStack(),(pose,path,id,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()){
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                    points[i[0]++]=p.x;
                    points[i[0]++]=p.y;
                    points[i[0]++]=p.z;
                }
            });
            return points;
        }

        void change(Work from,Work to,float before,float after) {
            var end=draw(from,before,from==WADE_FEED?.5F:0,1);
            shore.tick(to.ordinal(),0,before,after);
            assertArrayEquals(end,draw(to,before,0,0),.00001F);
        }
    }

    @Test void waterEntryReversalAndExitKeepTheIncomingStride() {
        for(boolean young:new boolean[]{false,true}) {
            var f=new Frame(young);
            f.shore.tick(IDLE.ordinal(),0,.48F,.48F);
            var dry=f.draw(IDLE,.48F,0,-1);
            assertArrayEquals(dry,f.draw(WADE,.48F,0,.5F)); // packet before tick
            f.change(IDLE,WADE,.48F,.39F);
            f.shore.tick(WADE.ordinal(),0,.39F,.32F);
            f.shore.tick(WADE.ordinal(),0,.32F,.27F);
            f.change(WADE,IDLE,.27F,.25F);
            for(int i=0;i<8;i++)f.change(IDLE,IDLE,.25F,.25F);
            assertArrayEquals(f.draw(IDLE,.25F,0,-1),f.draw(IDLE,.25F,0,1));
        }
    }

    @Test void wadeToFloatAndBackFinishesOnEachAuthoredPose() {
        for(boolean young:new boolean[]{false,true}) {
            var f=new Frame(young);
            f.shore.tick(WADE.ordinal(),0,.24F,.24F);
            for(var next:new Work[]{SWIM,WADE}) {
                f.change(next==SWIM?WADE:SWIM,next,.24F,.24F);
                for(int i=1;i<6;i++)f.change(next,next,.24F,.24F);
                assertArrayEquals(f.draw(next,.24F,0,-1),f.draw(next,.24F,0,1));
            }
        }
    }

    @Test void aLaterWaterBiteDoesNotReplayThePreviousDip() {
        var f=new Frame(false);
        f.shore.tick(WADE_FEED.ordinal(),.98F,0,0);
        for(int i=0;i<240;i++)f.shore.tick(WADE.ordinal(),0,0,0);
        f.shore.tick(WADE_FEED.ordinal(),0,0,0);
        f.draw(WADE_FEED,0,0,.5F);
        assertEquals(0F,f.state.feed);
    }

    @Test void joinMidDipAndInterruptionHoldTheOldPhaseUntilTheLift() {
        for(boolean young:new boolean[]{false,true}) {
            var f=new Frame(young);
            f.shore.tick(WADE_FEED.ordinal(),.5F,0,0);
            var down=f.draw(WADE_FEED,0,.5F,-1);
            assertArrayEquals(down,f.draw(WADE_FEED,0,.5F,.3F));
            f.change(WADE_FEED,WADE,0,0);
            f.change(WADE,WADE,0,0);
            var part=f.draw(WADE,0,0,.45F);
            f.draw(WADE,0,0,.98F);
            assertArrayEquals(part,f.draw(WADE,0,0,.45F));
            var up=f.draw(WADE,0,0,-1);
            float distance=0;
            for(int i=0;i<part.length;i++)distance=Math.max(distance,Math.min(Math.abs(part[i]-down[i]),Math.abs(part[i]-up[i])));
            assertTrue(distance>.08F);
            for(int i=2;i<6;i++)f.change(WADE,WADE,0,0);
            assertArrayEquals(up,f.draw(WADE,0,0,1));
        }
    }
}
