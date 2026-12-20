package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Manatee.Pose;

import static org.junit.jupiter.api.Assertions.*;

class ManateeGrazePoseTests {
    private record Frame(Vector3f lip,float lowest,float[] stroke) {}

    private static final class Rig {
        final ManateeModel model;
        final ModelPart body,head,snout,rump,paddle;
        final ManateeRenderState state=new ManateeRenderState();

        Rig(boolean calf) {
            var root=(calf?ManateeModel.createCalfLayer():ManateeModel.createBodyLayer()).bakeRoot();
            model=new ManateeModel(root);
            body=root.getChild("body");
            head=body.getChild("head");
            snout=head.getChild("snout");
            rump=body.getChild("rump");
            paddle=rump.getChild("paddle");
            state.calf=state.isBaby=calf;
            state.pose=Pose.GRAZE;
        }

        Frame sample(float nuzzle) {
            state.nuzzle=nuzzle;
            model.setupAnim(state);
            var stack=new PoseStack();
            body.translateAndRotate(stack);
            head.translateAndRotate(stack);
            // In blocks relative to the feet, facing +Z. The second adult cube is the lower lip.
            var lip=new Vector3f();
            float[] bottom={Float.POSITIVE_INFINITY};
            snout.visit(stack,(part,path,index,cube)->{
                if(index==(state.calf?0:1)) {
                    part.pose().transformPosition(0,(cube.minY+cube.maxY)/32,cube.minZ/16,lip);
                    lip.set(lip.x,ManateeModel.FLOOR/16-lip.y,-lip.z);
                }
                var point=new Vector3f();
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    part.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    bottom[0]=Math.min(bottom[0],ManateeModel.FLOOR/16-point.y);
                }
            });
            return new Frame(lip,bottom[0],new float[]{
                    body.y,body.xRot,body.yRot,body.zRot,rump.xRot,rump.yRot,paddle.xRot,paddle.yRot,
                    body.getChild("flipper_l").xRot,body.getChild("flipper_r").xRot,head.xRot,snout.xRot});
        }
    }

    @Test void lowerLipSweepsBothWaysWithoutDiggingDeeperOrBreakingTheStroke() {
        var rig=new Rig(false);
        for(int tick=0;tick<80;tick++) {
            rig.state.ageInTicks=tick*.5F;
            var neutral=rig.sample(0);
            for(int sign:new int[]{-1,1}) {
                var peak=rig.sample(sign);
                assertEquals(sign*.14F,peak.lip.x,.025F);
                assertEquals(.086F,peak.lip.y,.035F);
                assertEquals(.84F,peak.lip.z,.065F);
                assertTrue(peak.lowest>=-.002F,"peak at "+tick);
                for(float pulse:new float[]{.25F,.5F,.75F,1F}) {
                    var frame=rig.sample(sign*pulse);
                    assertTrue(frame.lowest>=neutral.lowest-.0001F,"tick "+tick+" pulse "+pulse);
                    assertArrayEquals(neutral.stroke,frame.stroke,.00001F);
                }
            }
            assertEquals(neutral.lip,rig.sample(0).lip);
        }
    }

    @Test void grazeWeightAndPulseEaseTheSweep() {
        var rig=new Rig(false);
        var neutral=rig.sample(0);
        var start=rig.sample(.1F);
        var peak=rig.sample(1);
        assertTrue(start.lip.x>0&&start.lip.x<peak.lip.x*.05F);
        assertTrue(peak.lip.x>neutral.lip.x+.1F);
        rig.state.weight=new float[Pose.values().length];
        rig.state.weight[Pose.GRAZE.ordinal()]=.25F;
        rig.state.weight[Pose.DESCEND.ordinal()]=.75F;
        rig.sample(1);
        assertEquals(Math.toRadians(-1.25),rig.snout.yRot,.0001);
    }

    @Test void stalePulsesNeverMoveCalvesOrInterruptOtherPoses() {
        for(boolean calf:new boolean[]{false,true}) {
            var rig=new Rig(calf);
            for(var pose:Pose.values()) {
                if(!calf&&pose==Pose.GRAZE) continue;
                rig.state.pose=pose;
                var neutral=rig.sample(0);
                assertEquals(neutral.lip,rig.sample(1).lip,pose.name());
                assertEquals(neutral.lip,rig.sample(-1).lip,pose.name());
            }
        }
    }
}
