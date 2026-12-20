package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Narwhal;
import org.realisticworldgen.fabric.NarwhalReplyTests;

import static org.junit.jupiter.api.Assertions.*;

class NarwhalReplyPoseTests {
    private final ModelPart root=NarwhalModel.createBodyLayer().bakeRoot();
    private final NarwhalModel model=new NarwhalModel(root);
    private final ModelPart body=root.getChild("body");
    private final ModelPart head=body.getChild("head");
    private final ModelPart flukes=body.getChild("mid").getChild("stock").getChild("flukes");

    // World coordinates at yaw zero. A pose must remain inside the actual water check.
    private Vector3f nose(NarwhalRenderState s) {
        model.setupAnim(s);
        var bounds=NarwhalReplyTests.envelope(s.tusked);
        var point=new Vector3f();
        var tip=new Vector3f();
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            if(path.contains("/mid")||!s.tusked&&path.contains("/tusk")) return;
            for(float x:new float[]{cube.minX,cube.maxX}) for(float y:new float[]{cube.minY,cube.maxY})
                for(float z:new float[]{cube.minZ,cube.maxZ}) {
                    pose.pose().transformPosition(x/16,y/16,z/16,point);
                    point.set(point.x,1.501F-point.y,-point.z);
                    assertTrue(bounds.contains(point.x,point.y,point.z),()->path+" outside checked water "+point);
                }
            if(path.endsWith(s.tusked?"/tusk4":"/melon")) {
                pose.pose().transformPosition(0,0,cube.minZ/16,tip);
                tip.set(tip.x,1.501F-tip.y,-tip.z);
            }
        });
        return tip;
    }

    @Test void eachSideLeadsWithTheHeadAndKeepsTheSwimBeat() {
        var s=new NarwhalRenderState();
        for(boolean tusked:new boolean[]{false,true}) for(int sign:new int[]{-1,1}) {
            s.tusked=tusked;
            for(int i=0;i<48;i++) {
                s.individual=i/48F;
                s.ageInTicks=i*347.5F;
                s.work=Narwhal.Work.CRUISE;
                s.answer=0;
                var straight=nose(s);
                var last=straight;
                float beat=flukes.xRot;
                var fin=body.getChild(sign==1?"fin_left":"fin_right");
                float before=fin.xRot;
                s.work=sign==1?Narwhal.Work.ANSWER_LEFT:Narwhal.Work.ANSWER_RIGHT;
                for(int frame=1;frame<=10;frame++) {
                    s.answer=sign*frame*.1F;
                    var now=nose(s);
                    assertTrue(now.distance(last)<.14F,"smooth lateral turn");
                    assertEquals(beat,flukes.xRot);
                    last=now;
                }
                assertTrue(sign*(last.x-straight.x)>(tusked?.46F:.15F),"faces the caller");
                assertTrue(fin.xRot>before+.25F,"near fin sculls");
            }
        }
    }

    @Test void aFullBreathOrTuskSweepOverridesTheReply() {
        var s=new NarwhalRenderState();
        for(var work:new Narwhal.Work[]{Narwhal.Work.BREATHE,Narwhal.Work.STUN,Narwhal.Work.SPAR}) {
            s.work=work;
            s.up=work==Narwhal.Work.BREATHE?1:0;
            s.sweep=1-s.up;
            s.answer=0;
            model.setupAnim(s);
            float yaw=head.yRot,roll=body.zRot,fin=body.getChild("fin_right").xRot;
            s.answer=-1;
            model.setupAnim(s);
            assertEquals(yaw,head.yRot);
            assertEquals(roll,body.zRot);
            assertEquals(fin,body.getChild("fin_right").xRot);
        }
    }
}
