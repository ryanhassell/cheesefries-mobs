package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.MooseRenderState.Pose.*;

class MooseGrazingTests {
    @Test void workDoesNotSnapTheMuzzle() {
        var root=MooseModel.createBodyLayer().bakeRoot();
        var model=new MooseModel(root);
        var s=new MooseRenderState();
        var neck=root.getChild("body").getChild("neck");
        for(int i=0;i<=16;i++){
            s.graze=i/16F;
            s.pose=IDLE;
            model.setupAnim(s);
            float pitch=neck.xRot;
            s.pose=GRAZE;
            model.setupAnim(s);
            assertEquals(pitch,neck.xRot);
        }
    }

    @Test void plantedBiteAndEarlyReversalKeepTheSolesOnTheFloor() {
        var root=MooseModel.createBodyLayer().bakeRoot();
        var model=new MooseModel(root);
        var s=new MooseRenderState();
        var p=new Vector3f();
        for(int phase=0;phase<6;phase++) {
            s.individual=phase/6F;
            float value=0;
            for(int frame=0;frame<144;frame++) {
                boolean down=frame<20||frame>=26&&frame<100;
                s.ageInTicks=80+frame/3F;
                s.pose=down?GRAZE:IDLE;
                s.graze=value=Math.clamp(value+(down?1/48F:-1/24F),0,1);
                model.setupAnim(s);
                var floor=new float[5];
                root.visit(new PoseStack(),(pose,path,i,c)->{
                    int part=path.startsWith("/body/leg")?path.charAt(9)-'0':4;
                    for(var face:c.polygons)for(var v:face.vertices()){
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                        floor[part]=Math.max(floor[part],16*p.y);
                    }
                });
                for(int i=0;i<4;i++)assertEquals(24F,floor[i],.01F);
                assertTrue(floor[4]<=24.01F);
            }
        }
    }

    @Test void aMovingApproachKeepsItsStrideAtTheFirstBite() {
        var root=MooseModel.createBodyLayer().bakeRoot();
        var model=new MooseModel(root);
        var body=root.getChild("body");
        var s=new MooseRenderState();
        s.walkAnimationSpeed=s.grazeApproach=.3F;
        s.walkAnimationPos=4;
        s.pose=WALK;
        model.setupAnim(s);
        var front=body.getChild("leg0");
        float before=front.xRot;
        s.pose=GRAZE;
        s.graze=0;
        model.setupAnim(s);
        assertEquals(before,front.xRot);
        s.graze=1;
        model.setupAnim(s);
        float full=front.zRot;
        s.pose=WADE;
        model.setupAnim(s);
        assertEquals(full,front.zRot);
        assertTrue(full<-.5F);
    }
}
