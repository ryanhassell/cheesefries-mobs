package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.BeaverMeal;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;
import static org.junit.jupiter.api.Assertions.*;

class BeaverRigTests {
    private static BeaverModel rig() {return new BeaverModel(BeaverModel.createBodyLayer().bakeRoot());}

    private static Vec3 lip(BeaverModel model,float scale) {
        var stack=new PoseStack();
        for(var joint:model.snout())joint.translateAndRotate(stack);
        var p=stack.last().pose().transformPosition(new Vector3f(0,0,-3.5F/16));
        return new Vec3(p.x,1.5-p.y,-p.z).scale(scale);
    }

    @Test void sharingBringsBothMuzzlesToThePlantWithoutMovingTheirHindFeet() {
        var cue=new BeaverMeal(new UUID(1,2),0,Vec3.ZERO,new Vec3(0,0,1.5));
        for(boolean kit:new boolean[]{false,true})for(int phase=0;phase<4;phase++) {
            var model=rig();
            var s=new BeaverRenderState();
            s.isBaby=kit;
            s.ageScale=kit?.5F:1;
            s.work=kit?0:1;
            s.doing=kit?Doing.IDLE:Doing.GNAW;
            s.individual=phase*.25F;
            s.yRot=phase%2==0?26:-26;
            Vec3 previous=null;
            float closure=0;
            for(int i=0;i<=BeaverMeal.DURATION*4;i++) {
                s.meal=i*.25F;
                s.ageInTicks=240+s.meal;
                model.setupAnim(s);
                var point=lip(model,s.ageScale);
                if(previous!=null)assertTrue(previous.distanceTo(point)<.055,"jump at "+s.meal);
                previous=point;
                closure=Math.max(closure,model.muzzle.xRot);
                float[] bounds={10,10,10,0};
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        float height=(1.5F-p.y)*s.ageScale;
                        bounds[0]=Math.min(bounds[0],height);
                        if(path.endsWith("/foot_l"))bounds[1]=Math.min(bounds[1],height);
                        if(path.endsWith("/foot_r"))bounds[2]=Math.min(bounds[2],height);
                        bounds[3]=Math.max(bounds[3],-p.z*s.ageScale);
                    }
                });
                assertTrue(bounds[0]>-.002,"ground penetration "+bounds[0]);
                assertEquals(0,bounds[1],.001);
                assertEquals(0,bounds[2],.001);
                assertTrue(bounds[3]<(kit?.49:.90),"overlap at minimum gap");
                if(s.meal==BeaverMeal.PASS) {
                    var world=kit?cue.kit().add(-point.x,point.y,-point.z):point;
                    assertTrue(world.distanceTo(cue.mouth(kit))<.022,"fleck detached "+world);
                    if(kit)assertTrue(model.paws[0].x<2.1&&model.paws[1].x>-2.1);
                }
                if(i==0||i==BeaverMeal.DURATION*4) {
                    s.meal=-1;
                    model.setupAnim(s);
                    assertEquals(0,point.distanceTo(lip(model,s.ageScale)),.00001);
                }
            }
            if(kit)assertTrue(closure>.14F);
            assertEquals(0,s.phase,"no forestry bite events");
        }
    }

    @Test void anInterruptedOfferCannotMaskAnAlarmSwimOrLog() {
        var s=new BeaverRenderState();
        s.isBaby=true;
        s.meal=BeaverMeal.PASS;
        assertEquals(BeaverMeal.PASS,s.sharingTime());
        s.slap=1;
        assertEquals(-1,s.sharingTime());
        s.slap=0;
        s.swim=1;
        assertEquals(-1,s.sharingTime());
        s.swim=0;
        s.haul=.5F;
        assertEquals(-1,s.sharingTime());
        s.haul=0;
        s.isBaby=false;
        assertEquals(-1,s.sharingTime());
        s.doing=Doing.GNAW;
        assertEquals(BeaverMeal.PASS,s.sharingTime());
        s.doing=Doing.THREAT;
        assertEquals(-1,s.sharingTime());
    }

    @Test void strokeAndRudderFollowTheSwimmer() {
        var model=rig();
        var s=new BeaverRenderState();
        s.swim=1;
        s.ageInTicks=3;
        model.setupAnim(s);
        assertTrue(model.paws[2].xRot>model.paws[3].xRot+.7);
        assertTrue(model.paws[2].z>model.paws[3].z+1.5);
        assertTrue(model.tail.yRot>0&&model.paddle.yRot<0);
        s.ageInTicks=10;
        model.setupAnim(s);
        assertTrue(model.paws[2].xRot<model.paws[3].xRot-.7);
        float low=model.tail.xRot;
        s.slap=1;
        model.setupAnim(s);
        assertTrue(model.tail.xRot>low+.75);
        s.swim=s.slap=0;
        model.setupAnim(s);
        assertEquals(0,model.paws[2].xRot);
        assertEquals(4.6F,model.paws[3].z);
    }

    @Test void chewOnHaunchesAndPackOnAllFours() {
        var model=rig();
        var s=new BeaverRenderState();
        s.doing=Doing.GNAW;
        s.work=1;
        float min=0,max=0;
        for(int tick=0;tick<100;tick++) {
            s.phase=tick*.01F;
            model.setupAnim(s);
            assertTrue(model.chest.xRot<-.6&&model.paws[0].xRot<-.9);
            min=Math.min(min,model.muzzle.xRot);
            max=Math.max(max,model.muzzle.xRot);
        }
        assertTrue(max-min>.17F);
        s.doing=Doing.BUILD;
        model.setupAnim(s);
        assertTrue(model.chest.xRot>=0&&model.paws[0].xRot>-.4);
        s.isBaby=true;
        model.setupAnim(s);
        assertTrue(model.head.xScale>1&&model.paddle.zScale<1);
        s.isBaby=false;
        model.setupAnim(s);
        assertEquals(1,model.head.xScale);
        assertEquals(1,model.paddle.zScale);
    }
}
