package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.fauna.Giraffe.Work;
import org.realisticworldgen.fabric.fauna.GiraffeKickGoal;
import org.realisticworldgen.fabric.mob.Tell;

import static org.junit.jupiter.api.Assertions.*;

class GiraffeKickPoseTests {
    private static final class Rig {
        final GiraffeModel model=new GiraffeModel(GiraffeModel.createBodyLayer().bakeRoot(),false);
        final GiraffeRenderState state=new GiraffeRenderState();
        final String leg;

        Rig(boolean left) {
            state.individual=left?.25F:.75F;
            state.scale=1;
            leg=left?"leg_fl":"leg_fr";
        }

        // A bottom corner of the actual striking hoof, in model units.
        Vector3f hoof(Work work,int kick,float pos,float speed) {
            state.work=work;
            state.kick=kick;
            state.walkAnimationPos=pos;
            state.walkAnimationSpeed=speed;
            model.setupAnim(state);
            var stack=new PoseStack();
            model.root().translateAndRotate(stack);
            var part=model.root().getChild(leg);
            part.translateAndRotate(stack);
            return stack.last().pose().transformPosition(2/16F,26/16F,2/16F,new Vector3f()).mul(16);
        }
    }

    @Test void theForelegDropsBackBeforeTheKickCounterClears() {
        for(boolean left:new boolean[]{false,true}) {
            var rig=new Rig(left);
            var round=new GiraffeKickGoal.Round();
            round.begin(true,false,true);
            for(int t=0;t<Tell.MIN;t++) {
                rig.hoof(Work.KICK,round.tell().sync(),0,0);
                float u=t/(float)Tell.MIN;
                assertEquals(-.85F*u*u*(3-2*u),rig.model.root().getChild(rig.leg).xRot,.00001F);
                round.tick(true,false,true,2);
            }
            assertTrue(round.struck());
            Vector3f last=null;
            float peak=0;
            for(int k=-GiraffeKickGoal.KICK_TICKS;k<0;k++) {
                Vector3f foot=rig.hoof(Work.KICK,k,0,0);
                assertTrue(foot.y<=Gait.GROUND+.001F);
                peak=Math.max(peak,-rig.model.root().getChild(rig.leg).xRot);
                if(last!=null)assertTrue(last.distance(foot)<7,"jump during stroke");
                last=foot;
            }
            assertEquals(1.5454F,peak,.001F);
            assertTrue(last.distance(rig.hoof(Work.IDLE,0,0,0))<1.5F,"jump on release");
        }
    }

    @Test void releaseIntoMotionAddsLessThanOneAndAHalfUnitsToAnOrdinaryGaitStart() {
        for(boolean left:new boolean[]{false,true}) {
            var rig=new Rig(left);
            var last=rig.hoof(Work.KICK,-1,0,0);
            var rest=rig.hoof(Work.IDLE,0,0,0);
            for(var work:new Work[]{Work.WALK,Work.GALLOP}) {
                float stride=(work==Work.WALK?GiraffeModel.PACE:GiraffeModel.GALLOP).stride();
                for(int i=0;i<32;i++) {
                    var foot=rig.hoof(work,0,stride*i/32,work==Work.WALK?.4F:1);
                    assertTrue(last.distance(foot)<rest.distance(foot)+1.5F,"extra jump into "+work);
                }
            }
        }
    }
}
