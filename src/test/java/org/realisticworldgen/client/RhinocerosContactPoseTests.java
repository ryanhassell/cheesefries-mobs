package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WhiteRhinoceros.Work;

import static org.junit.jupiter.api.Assertions.*;

class RhinocerosContactPoseTests {
    private static final class Rig {
        final boolean calf;
        final ModelPart root,rig,neck,head;
        final RhinocerosModel model;
        final RhinocerosRenderState s=new RhinocerosRenderState();
        Rig(boolean calf,Work work) {
            this.calf=calf;
            root=(calf?RhinocerosModel.createCalfLayer():RhinocerosModel.createBodyLayer()).bakeRoot();
            model=new RhinocerosModel(root,calf);
            rig=root.getChild("rig");
            neck=rig.getChild("neck");
            head=neck.getChild("head");
            s.isBaby=calf;
            s.work=work;
            s.walkAnimationSpeed=.4F;
        }
        Vector3f nose(float tick,int turn) {
            s.call=tick;
            s.callTurn=turn;
            model.setupAnim(s);
            var p=new PoseStack();
            rig.translateAndRotate(p);
            neck.translateAndRotate(p);
            head.translateAndRotate(p);
            return p.last().pose().transformPosition(0,0,calf?-.46F:-1F,new Vector3f()).mul(16);
        }
        float lowestHeadPoint() {
            float[] y={-100};
            var v=new Vector3f();
            root.visit(new PoseStack(),(p,path,index,cube)->{
                if(path.contains("/head")) for(var face:cube.polygons) for(var vertex:face.vertices()) {
                    p.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),v);
                    y[0]=Math.max(y[0],v.y*16);
                }
            });
            assertTrue(y[0]>0);
            return y[0];
        }
    }

    @Test void visibleCallTurnsTowardEitherSideWithNoNewGroundOrGaitInterference() {
        for(boolean calf:new boolean[]{true,false}) for(Work w:new Work[]{Work.IDLE,Work.GRAZE,Work.WALK}) {
            var r=new Rig(calf,w);
            var rest=new Rig(calf,w);
            int end=calf?16:40;
            for(int i=0;i<=end*2;i++) {
                float tick=i*.5F;
                r.s.ageInTicks=rest.s.ageInTicks=tick;
                r.s.walkAnimationPos=rest.s.walkAnimationPos=tick*.3F;
                var before=rest.nose(-1,0);
                var left=r.nose(tick,-25);
                var right=r.nose(tick,25);
                if(i==0||tick==end) assertEquals(0,before.distance(right),1e-5F);
                if(tick==8) {
                    assertTrue(before.y-right.y>2,"chin lift");
                    assertTrue(left.x>2&&right.x< -2,"turn to caller");
                    assertTrue(r.head.getChild("ear_l").yRot>.6F,"ear turn");
                }
                assertTrue(r.lowestHeadPoint()<=Math.max(24.01F,rest.lowestHeadPoint()+.01F));
                for(String limb:new String[]{"leg_fl","leg_fr","leg_hl","leg_hr"}) {
                    var a=r.rig.getChild(limb);
                    var b=rest.rig.getChild(limb);
                    assertEquals(a.y,b.y);
                    assertEquals(a.xRot,b.xRot);
                }
            }
        }
    }

    @Test void twoDistinctBreathsOnlyAfterTheListeningPause() {
        var r=new Rig(false,Work.IDLE);
        float high=r.nose(10,0).y;
        assertEquals(high,r.nose(20,0).y,1e-5F);
        assertTrue(r.nose(23.5F,0).y>high+1);
        assertEquals(high,r.nose(27,0).y,1e-5F);
        assertTrue(r.nose(30.5F,0).y>high+1);
    }

    @Test void chargeWarningsAndOtherPriorityStatesSuppressStaleCalls() {
        for(boolean calf:new boolean[]{true,false}) for(var w:Work.values()) {
            if(w==Work.IDLE||w==Work.GRAZE||w==Work.WALK) continue;
            var r=new Rig(calf,w);
            r.s.tell=9;r.s.wallow=.42F;
            var rest=r.nose(-1,0);
            float ear=r.head.getChild("ear_r").zRot;
            assertEquals(0,rest.distance(r.nose(9,25)),1e-5F,w.name());
            assertEquals(ear,r.head.getChild("ear_r").zRot);
        }
    }
}
