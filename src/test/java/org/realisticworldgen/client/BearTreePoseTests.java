package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BearTreePoseTests {
    private static final class Rig {
        final BrownBearRenderState state=new BrownBearRenderState();
        final ModelPart root,body;
        final BrownBearModel model;
        float nearLeft,nearRight,nose,back,low,front,rear;

        Rig(boolean black) {
            state.black=black;
            state.fat=.35F;
            root=BrownBearModel.createBodyLayer(black).bakeRoot();
            body=root.getChild("body");
            model=new BrownBearModel(root,false);
        }

        void pose(float phase,float age) {
            state.phase=phase;
            state.ageInTicks=age;
            model.setupAnim(state);
            nearLeft=nearRight=nose=front=100;
            low=back=rear=-100;
            var point=new Vector3f();
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                if(path.endsWith("/salmon")) return;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point).mul(16);
                    low=Math.max(low,point.y);
                    front=Math.min(front,point.z);
                    rear=Math.max(rear,point.z);
                    if(path.endsWith("/leg0")) nearLeft=Math.min(nearLeft,point.z);
                    if(path.endsWith("/leg1")) nearRight=Math.min(nearRight,point.z);
                    if(path.endsWith("/snout")) nose=Math.min(nose,point.z);
                    if(path.equals("/body")&&index==1) back=Math.max(back,point.z);
                }
            });
        }

        float wristY(int side) {
            var pose=new PoseStack();
            model.toForepaw(pose,side);
            return pose.last().pose().transformPosition(0,13F/16,0,new Vector3f()).y*16;
        }
    }

    @Test void approachUsesTheAdjacentFaceAcrossCardinalDirectionsAndNegativeCoordinates() {
        var s=new BrownBearRenderState();
        s.x=-5.25;s.z=1.375;
        s.scale=1;
        for(int i=0;i<4;i++) {
            float yaw=90*i+8;
            s.mark=1;s.rub=0;
            BrownBearRenderer.alignToTree(s,yaw);
            assertEquals(new float[]{10,12,6,4}[i],s.treeDistance,.01F);
            assertEquals(new float[]{-4,2,4,-2}[i],s.treeSide,.01F);
            s.mark=0;s.rub=1;
            BrownBearRenderer.alignToTree(s,yaw+180F);
            assertEquals(new float[]{10,12,6,4}[i],s.treeDistance,.01F);
            assertEquals(new float[]{4,-2,-4,2}[i],s.treeSide,.01F);
        }
    }

    @Test void releasingTheTreeBlendsToIdleAndCannotReplayAfterLeavingView() {
        for(boolean rub:new boolean[]{true,false}) {
            var rig=new Rig(false);
            rig.state.rub=rub?1:0;
            rig.state.mark=rub?0:1;
            rig.state.treeSide=4;
            rig.pose(.99F,160);
            var contact=new BrownBearRenderer.TreeContact();
            contact.remember(rig.state);
            float last=rig.body.z;
            for(int i=1;i<=10;i++) {
                var frame=new BrownBearRenderState();
                frame.ageInTicks=160+i;
                contact.release(frame,1-i*.1F);
                rig.model.setupAnim(frame);
                assertTrue(Math.abs(last-rig.body.z)<1.6F);
                last=rig.body.z;
            }
            assertEquals(0,rig.body.x,.01F);
            assertEquals(0,rig.body.z,.01F);
            var later=new BrownBearRenderState();
            later.ageInTicks=320;
            contact.release(later,1);
            assertEquals(0,later.mark+later.rub);
        }
    }

    @Test void leavingTheTreeKeepsTheBodyOnTheSameArcWithoutSnappingItsHeading() {
        for(boolean rub:new boolean[]{false,true}) for(float initial:new float[]{1,.4F}) {
            var rig=new Rig(false);
            var s=rig.state;
            s.x=s.z=.5;
            s.scale=1;
            s.mark=rub?0:initial;
            s.rub=rub?initial:0;
            float raw=rub?-170:45,delta=rub?-10:45;
            s.bodyRot=raw;
            BrownBearRenderer.alignToTree(s,rub?180:90);
            rig.pose(.99F,160);
            var contact=new BrownBearRenderer.TreeContact();
            contact.remember(s);
            var last=new Vector3f(rig.body.x,0,rig.body.z).rotateY((float)Math.toRadians(s.bodyRot));
            for(float factor:new float[]{.99F,.5F,0}) {
                var frame=new BrownBearRenderState();
                frame.bodyRot=raw;
                frame.ageInTicks=160+initial*(1-factor)*10;
                frame.fat=s.fat;
                contact.release(frame,initial*factor);
                rig.model.setupAnim(frame);
                if(factor==.99F) {
                    var next=new Vector3f(rig.body.x,0,rig.body.z).rotateY((float)Math.toRadians(frame.bodyRot));
                    assertTrue(last.distance(next)<.3F,"body jumped "+last.distance(next)+" pixels at release");
                }
                assertEquals(raw+initial*factor*delta,frame.bodyRot,.01F);
            }
            var later=new BrownBearRenderState();
            later.ageInTicks=180;
            later.bodyRot=raw;
            contact.release(later,1);
            assertEquals(raw,later.bodyRot);
        }
    }

    @Test void risingAndSettlingStayOutsideTheLog() {
        for(boolean rub:new boolean[]{false,true}) for(boolean black:new boolean[]{false,true}) {
            var rig=new Rig(black);
            rig.state.rub=rub?1:0;
            rig.state.mark=rub?0:1;
            for(int step=0;step<=100;step++) {
                rig.pose(step/100F,step*1.6F);
                float depth=rub?rig.rear:-rig.front;
                assertTrue(depth<=8.12F,"tree depth "+depth+" at "+step+" rub="+rub);
                assertEquals(24,rig.low,.09F);
            }
        }
    }

    @Test void backRubSlidesShouldersAlongTheBarkWithoutRakingTheAir() {
        for(boolean black:new boolean[]{false,true}) for(float distance:new float[]{8,11.5F,15}) {
            var rig=new Rig(black);
            rig.state.rub=1;
            rig.state.treeDistance=distance;
            float min=100,max=-100;
            for(int tick=0;tick<32;tick++) {
                rig.pose(.3F+tick/160F,97+tick);
                assertEquals(distance,rig.back,.15F,"back must touch the tree");
                assertEquals(24,rig.low,.09F,"feet must stay planted");
                assertTrue(Math.abs(rig.wristY(0)-rig.wristY(1))<3);
                min=Math.min(min,rig.body.y);
                max=Math.max(max,rig.body.y);
            }
            assertTrue(max-min>1,"the back should move up and down");
        }
    }

    @Test void eachScratchDragsTheActivePawDownTheBarkWhileKeepingTheMuzzleClear() {
        for(boolean black:new boolean[]{false,true}) for(float distance:new float[]{8,11.5F,15}) {
            var rig=new Rig(black);
            rig.state.mark=1;
            rig.state.treeDistance=distance;
            for(int i=0;i<BrownBearModel.RAKE_TICKS.length;i++) {
                int tick=BrownBearModel.RAKE_TICKS[i];
                rig.pose((tick-5F)/BrownBearModel.RAKE_LENGTH,12);
                float raised=rig.wristY(i%2);
                // The server emits a bark hit as its timer advances, sending phase in whole percent.
                float phase=(int)((tick-1F)/BrownBearModel.RAKE_LENGTH*100)/100F;
                rig.pose(phase,12);
                assertEquals(-distance,i%2==0?rig.nearLeft:rig.nearRight,.2F,"contact at "+tick);
                assertTrue(rig.wristY(i%2)>raised+4,"downstroke at "+tick);
                assertTrue(rig.nose> -distance,"nose inside bark");
                assertEquals(24,rig.low,.09F,"hind paws floated");
            }
        }
    }
}
