package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Marmot;

import static org.junit.jupiter.api.Assertions.*;

class MarmotAlarmPoseTests {
    private static final class Rig {
        final MarmotModel model;
        final MarmotRenderState s=new MarmotRenderState();
        final ModelPart root,body,head,tail;

        Rig(boolean pup) {
            s.isBaby=pup;
            root=(pup?MarmotModel.createYoungLayer():MarmotModel.createBodyLayer()).bakeRoot();
            model=new MarmotModel(root,pup);
            body=root.getChild("body");
            head=body.getChild("head");
            tail=body.getChild("tail");
        }

        Vector3f nose(float age) {
            s.warningAge=age;
            model.setupAnim(s);
            var pose=new PoseStack();
            body.translateAndRotate(pose);
            head.translateAndRotate(pose);
            head.getChild("muzzle").translateAndRotate(pose);
            return pose.last().pose().transformPosition(0,0,(s.isBaby?-1F:-2F)/16,new Vector3f()).mul(16);
        }
    }

    @Test void listenerLiftsItsNoseThenFlagsItsTailAndSettles() {
        for(boolean pup:new boolean[]{false,true}) for(var work:new Marmot.Work[]{Marmot.Work.GRAZE,Marmot.Work.IDLE}) {
            var r=new Rig(pup);
            r.s.work=work;
            for(int age=0;age<90;age+=3) {
                r.s.ageInTicks=age;
                var before=r.nose(0);
                float tail=r.tail.xRot;
                var prev=before;
                for(int step=1;step<=4*Marmot.LISTEN_TICKS;step++) {
                    float time=step*.25F;
                    var nose=r.nose(time);
                    assertTrue(nose.distance(prev)<.46F,"head jumps during the warning");
                    if(time==1) assertEquals(tail,r.tail.xRot,.001F);
                    if(time==5) {
                        assertTrue(before.y-nose.y>.9F,"muzzle did not lift");
                        assertTrue(r.tail.xRot-tail>.7F,"tail stayed down");
                    }
                    prev=nose;
                }
                assertEquals(0,before.distance(prev),.001F);
                assertEquals(tail,r.tail.xRot,.001F);
            }
        }
    }

    @Test void warningLeavesTheEscapeStrideIntact() {
        for(boolean pup:new boolean[]{false,true}) for(float speed:new float[]{.2F,.85F}) {
            var r=new Rig(pup);
            r.s.walkAnimationSpeed=speed;
            for(int frame=0;frame<64;frame++) {
                r.s.walkAnimationPos=frame*.25F;
                for(var leg:new ModelPart[]{r.body.getChild("leg_fl"),r.body.getChild("leg_fr"),
                        r.root.getChild("leg_hl"),r.root.getChild("leg_hr")}) {
                    var normal=r.nose(0);
                    var foot=leg.storePose();
                    assertTrue(r.nose(5).y<normal.y);
                    assertEquals(foot,leg.storePose());
                }
            }
        }
    }

    @Test void burrowingAndTheLookoutsOwnPosesTakePriority() {
        for(boolean pup:new boolean[]{false,true}) for(var work:Marmot.Work.values()) {
            var r=new Rig(pup);
            r.s.work=work;
            for(float sink:new float[]{0,.01F,.6F,1}) for(float stand:new float[]{0,.5F,1}) {
                if(sink==0&&stand==0&&!MarmotRenderer.upright(work)) continue;
                r.s.sink=sink;r.s.stand=stand;
                var nose=r.nose(0);
                var tail=r.tail.storePose();
                assertEquals(0,nose.distance(r.nose(5)),.001F);
                assertEquals(tail,r.tail.storePose());
            }
        }
    }
}
