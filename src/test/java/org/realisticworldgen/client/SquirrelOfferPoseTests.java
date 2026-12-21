package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SquirrelOfferPoseTests {
    private static final class Rig {
        final ModelPart root=SquirrelModel.createBodyLayer().bakeRoot();
        final SquirrelModel model=new SquirrelModel(root);
        final SquirrelRenderState s=new SquirrelRenderState();

        Vector3f nose(float phase) {
            s.offer=phase;
            model.setupAnim(s);
            var pose=new PoseStack();
            for(var part:model.mouth()) part.translateAndRotate(pose);
            return pose.last().pose().transformPosition(0,0,-2.5F/16,new Vector3f()).mul(16);
        }

        void checkFeet(boolean raised) {
            var p=new Vector3f();
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                float low=-100;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p).mul(16);
                    low=Math.max(low,p.y);
                }
                assertTrue(low<24.08F,path);
                if(path.contains("/leg_")) assertEquals(24,low,.08F);
                if(raised&&path.contains("/arm_")) assertTrue(low<23,path);
            });
        }
    }

    @Test void twoSniffsWithEmptyPawsAndPlantedHindFeet() {
        for(boolean kit:new boolean[]{false,true}) for(float individual:new float[]{0,.3F,.7F}) {
            var r=new Rig();
            r.s.sit=1;r.s.isBaby=kit;r.s.individual=individual;
            var before=r.nose(0);
            var last=before;
            int peaks=0;
            boolean up=false;
            for(int tick=1;tick<=26;tick++) {
                r.s.ageInTicks=tick;
                var nose=r.nose((tick*100/26)/100F);
                r.checkFeet(tick>=8&&tick<=18);
                assertTrue(nose.distance(last)<.8F,"jump at "+tick);
                if(tick==9) assertTrue(before.y-nose.y>(kit?1.5F:2.25F),"nose stayed down");
                if(up&&nose.y>last.y) peaks++;
                up=nose.y<last.y;
                last=nose;
            }
            assertEquals(2,peaks);
            assertEquals(0,last.distance(r.nose(0)),.001F);
        }
    }

    @Test void looksTowardTheOfferAndYieldsToOtherWork() {
        var r=new Rig();
        var s=r.s;
        s.sit=1;
        s.yRot=45;
        var left=r.nose(.5F);
        s.yRot=-45;
        assertTrue(r.nose(.5F).x-left.x>2);
        for(int i=0;i<6;i++) {
            s.carry=i==0?1:0;
            s.bark=i==1?1:0;
            s.leaping=i==2?1:0;
            s.dig=i==3?1:0;
            s.den=i==4?1:0;
            s.chew=i==5?1:0;
            assertEquals(0,r.nose(0).distance(r.nose(.5F)),.001F);
        }
    }
}
