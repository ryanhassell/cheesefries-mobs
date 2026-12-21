package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.RaidNestGoal;

import static org.junit.jupiter.api.Assertions.*;

class BearHiveReachTests {
    private static final class Rig {
        final BrownBearRenderState s=new BrownBearRenderState();
        final BrownBearModel model;
        final ModelPart root;

        Rig(boolean black,boolean cub) {
            root=(cub?BrownBearModel.createCubLayer(black):BrownBearModel.createBodyLayer(black)).bakeRoot();
            model=new BrownBearModel(root,cub);
            s.isBaby=cub;
            s.black=black;
            s.climbing=true;
        }
        Vector3f wrist(int i) {
            var pose=new PoseStack();
            model.toForepaw(pose,i);
            return pose.last().pose().transformPosition(0,s.isBaby?7/16F:13/16F,0,new Vector3f()).mul(16);
        }
        void checkContact(int moving,boolean hooked) {
            float[] z={100,100,100,100},inner={100},cheek={0};
            var point=new Vector3f();
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                if(path.endsWith("/salmon"))return;
                int leg=path.startsWith("/body/leg")?path.charAt(path.length()-1)-'0':-1;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point).mul(16);
                    assertTrue(point.y<=24.01F&&point.z>=-8.35F,path);
                    if(leg>=0)z[leg]=Math.min(z[leg],point.z);
                    if(leg==moving)inner[0]=Math.min(inner[0],Math.abs(point.x));
                    if(path.startsWith("/body/head"))cheek[0]=Math.max(cheek[0],Math.abs(point.x));
                }
            });
            assertEquals(-8.08F,z[1-moving],.05F);
            assertEquals(-8.08F,Math.min(z[2],z[3]),.05F);
            if(hooked) {
                assertEquals(-8.08F,z[moving],.05F);
                assertTrue(inner[0]>cheek[0],"paw "+inner[0]+" overlaps "+cheek[0]+" at "+s.phase);
                assertTrue(inner[0]<7*root.getChild("body").xScale,"detached shoulder");
            }
        }
    }

    @Test void oneClawHooksAndPullsWhileTheOtherKeepsItsHold() {
        for(boolean black:new boolean[]{false,true}) {
            var rig=new Rig(black,false);
            var s=rig.s;
            for(float fat:new float[]{0,.35F,1})for(int step=0;step<16;step++) {
                s.fat=fat;
                s.individual=step/16F;
                s.raiding=false;
                rig.model.setupAnim(s);
                int moving=step<8?1:0;
                var start=rig.wrist(moving);
                var planted=rig.wrist(1-moving);
                var previous=start;
                float lift=0;
                s.raiding=true;
                for(int t=0;t<RaidNestGoal.PASS_TICKS;t++) {
                    s.phase=(int)(t/(float)RaidNestGoal.PASS_TICKS*100)/100F;
                    rig.model.setupAnim(s);
                    var wrist=rig.wrist(moving);
                    lift=Math.max(lift,start.y-wrist.y);
                    assertEquals(0,planted.distance(rig.wrist(1-moving)),.001F);
                    rig.checkContact(moving,s.phase>=.51F&&s.phase<=.75F);
                    assertTrue(previous.distance(wrist)<3.7F,"sudden change at "+s.phase);
                    previous=wrist;
                }
                assertTrue(lift>3.5F,"missed the reach");
                assertEquals(0,start.distance(previous),.001F,"strike must finish back at the hold");
                s.phase=.55F;
                s.raiding=false;
                rig.model.setupAnim(s);
                assertEquals(0,start.distance(rig.wrist(moving)),.001F,"stale phase after cancellation");
            }
        }
    }

    @Test void cubClimbsAndOtherPosesIgnoreTheRaidClock() {
        for(boolean black:new boolean[]{false,true})for(boolean cub:new boolean[]{false,true}) {
            var rig=new Rig(black,cub);
            var s=rig.s;
            s.climbing=cub;
            s.phase=.55F;
            rig.model.setupAnim(s);
            var start=rig.wrist(1);
            s.raiding=true;
            rig.model.setupAnim(s);
            assertEquals(0,start.distance(rig.wrist(1)),.001F);
        }
    }

    @Test void stingDuringAReachKeepsTheHookAndPlantedPawsClear() {
        for(boolean black:new boolean[]{false,true}) {
            var rig=new Rig(black,false);
            var s=rig.s;
            var head=rig.root.getChild("body").getChild("head");
            s.raiding=true;
            s.phase=.58F;
            for(float fat:new float[]{0,.35F,1})for(int step=0;step<16;step++) {
                s.fat=fat;
                s.individual=step/16F;
                s.raidSting=0;
                rig.model.setupAnim(s);
                var left=rig.wrist(0);
                var right=rig.wrist(1);
                float pitch=head.xRot;
                for(int frame=1;frame<=20;frame++) {
                    s.raidSting=frame/20F;
                    rig.model.setupAnim(s);
                    rig.checkContact(step<8?1:0,true);
                    assertEquals(0,left.distance(rig.wrist(0)),.001F);
                    assertEquals(0,right.distance(rig.wrist(1)),.001F);
                    if(frame==10) assertTrue(head.xRot<pitch-.12F,"nose draws back");
                }
                assertEquals(pitch,head.xRot,.001F,"settled back into the reach");
            }
        }
    }

    @Test void groundShakeSettlesAndLeavesBothBitesAndCubsAlone() {
        for(boolean black:new boolean[]{false,true})for(boolean cub:new boolean[]{false,true}) {
            var rig=new Rig(black,cub);
            var s=rig.s;
            s.climbing=false;
            var head=rig.root.getChild("body").getChild("head");
            var ear=head.getChild("earL");
            for(boolean eating:new boolean[]{false,true}) {
                s.raiding=!eating;
                s.eatingComb=eating;
                s.combProgress=.25F;
                s.raidSting=0;
                rig.model.setupAnim(s);
                float yaw=head.yRot,pitch=head.xRot,rest=ear.zRot;
                var grip=rig.wrist(0);
                float low=0,high=0;
                for(int frame=1;frame<=20;frame++) {
                    s.raidSting=frame/20F;
                    rig.model.setupAnim(s);
                    low=Math.min(low,head.yRot-yaw);
                    high=Math.max(high,head.yRot-yaw);
                    if(cub||eating) assertEquals(pitch,head.xRot,.001F);
                    if(cub) assertEquals(rest,ear.zRot,.001F);
                    else if(frame==10) assertTrue(ear.zRot<rest-.2F);
                    assertEquals(0,grip.distance(rig.wrist(0)),.001F);
                }
                if(cub||eating) assertEquals(0,high-low,.001F);
                else assertTrue(low<-.18F&&high>.04F);
                assertEquals(yaw,head.yRot,.001F);
                assertEquals(rest,ear.zRot,.001F);
            }
        }
    }
}
