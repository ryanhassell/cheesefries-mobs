package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.ElephantSprayGoal.*;

class ElephantSprayPoseTests {
    private static final class Rig {
        final ModelPart root;
        final ElephantModel model;
        final ElephantRenderState state=new ElephantRenderState();
        Rig(boolean calf,boolean wet) {
            root=(calf?ElephantModel.createCalfLayer():ElephantModel.createBodyLayer()).bakeRoot();
            model=new ElephantModel(root);
            state.pose=ElephantRenderState.Pose.SPRAY;
            state.isBaby=calf;
            state.scoop=wet;
        }

        Vec3 tip(float time) {
            state.ageInTicks=time+140;
            state.sprayTime=time;
            model.setupAnim(state);
            var stack=new PoseStack();
            var part=root;
            for(String joint:new String[]{"head","tr1","tr2","tr3"}) {
                part=part.getChild(joint);
                part.translateAndRotate(stack);
            }
            var p=stack.last().pose().transformPosition(new Vector3f(0,(state.isBaby?3F:9F)/16,0));
            return new Vec3(p.x,1.5-p.y,-p.z);
        }
    }

    @Test void firstDropletsStartAtTheActualRaisedTipOnBothRigsAndBulls() {
        for(boolean calf:new boolean[]{false,true}) {
            var rig=new Rig(calf,calf);
            for(float scale:new float[]{1,1.15F}) for(int tick=JET;tick<=LAST;tick++) {
                var tip=rig.tip(tick).scale(scale);
                assertTrue(tip.distanceTo(jet(calf,scale,Vec3.ZERO,0,0))<.008,"emitter detached "+tip);
                assertTrue(tip.y>(calf?.9:2.8));
            }
        }
    }

    @Test void calfOnlyReachesBelowGradeWhenItCanDipInWater() {
        var wet=new Rig(true,true);
        var dry=new Rig(true,false);
        Vec3 tip=wet.tip(DIP);
        assertEquals(-1.0/9,tip.y,.015);
        assertEquals(.827,tip.z,.015);
        for(int i=0;i<=DURATION*2;i++) {
            assertTrue(dry.tip(i*.5F).y>0,"dry imitation through floor");
            assertTrue(wet.tip(i*.5F).y>=-.15,"scoop too deep");
        }
    }

    @Test void submergedTrunkFitsTheServerFootprintDuringEntryAndWithdrawal() {
        var rig=new Rig(true,true);
        for(int i=0;i<=DURATION*4;i++) {
            rig.tip(i*.25F);
            rig.root.visit(new PoseStack(),(pose,path,index,cube)->{
                if(!path.contains("/tr"))return;
                for(var face:cube.polygons) {
                    var vertices=face.vertices();
                    for(int k=0;k<vertices.length;k++) {
                        var a=vertices[k];
                        var b=vertices[(k+1)%vertices.length];
                        var p=pose.pose().transformPosition(a.worldX(),a.worldY(),a.worldZ(),new Vector3f());
                        // Include edges crossing the highest accepted surface as well
                        // as corners below it, even on the way back up.
                        if(p.y<1.475F) {
                            var end=pose.pose().transformPosition(b.worldX(),b.worldY(),b.worldZ(),new Vector3f());
                            if(end.y<=1.475F)continue;
                            p.lerp(end,(1.475F-p.y)/(end.y-p.y));
                        }
                        for(float yaw:new float[]{-1,1}) {
                            var v=new Vector3f(p).rotateY((float)Math.toRadians(yaw));
                            assertTrue(Math.abs(v.x)<=DIP_HALF_WIDTH&&-v.z>=DIP_NEAR&&-v.z<=DIP_FAR,
                                    "submerged trunk outside checked water "+v);
                        }
                    }
                }
            });
        }
    }

    @Test void feetStayPlantedAndTrunkClearsTusksDuringBothSweeps() {
        for(int kind=0;kind<3;kind++) {
            var rig=new Rig(kind!=0,kind==2);
            Vec3 prior=null;
            for(int i=0;i<=DURATION*2;i++) {
                Vec3 tip=rig.tip(i*.5F);
                if(prior!=null) assertTrue(prior.distanceTo(tip)<(kind==0?.32:.15),"tip jumps at "+i);
                prior=tip;
                float[] bounds={0,100,0,0,0,0};
                var v=new Vector3f();
                rig.root.visit(new PoseStack(),(pose,path,index,cube)->{
                    for(var face:cube.polygons) for(var corner:face.vertices()) {
                        pose.pose().transformPosition(corner.worldX(),corner.worldY(),corner.worldZ(),v).mul(16);
                        if(path.contains("/tr")) bounds[0]=Math.max(bounds[0],Math.abs(v.x));
                        if(path.contains("/tusk")) bounds[1]=Math.min(bounds[1],Math.abs(v.x));
                        if(path.contains("/fore")||path.contains("/hind")||path.contains("/leg_")) {
                            int leg=2+(path.contains("hind")||path.contains("leg_h")?2:0)+(path.endsWith("r")?1:0);
                            bounds[leg]=Math.max(bounds[leg],v.y);
                        }
                    }
                });
                assertTrue(bounds[0]<bounds[1],"trunk clips tusks at "+i);
                for(int foot=2;foot<6;foot++) assertEquals(24,bounds[foot],.01);
            }
        }
    }

    @Test void actionBeginsAndEndsAtTheCurrentIdlePose() {
        for(boolean calf:new boolean[]{false,true}) for(int tick:new int[]{0,DURATION}) {
            var rig=new Rig(calf,calf);
            var tip=rig.tip(tick);
            rig.state.pose=ElephantRenderState.Pose.IDLE;
            assertEquals(0,tip.distanceTo(rig.tip(tick)),.0001);
        }
    }
}
