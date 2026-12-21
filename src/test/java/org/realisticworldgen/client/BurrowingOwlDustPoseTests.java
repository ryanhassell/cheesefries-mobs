package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.fabric.fauna.PerchBird.Act;

import static org.junit.jupiter.api.Assertions.*;

class BurrowingOwlDustPoseTests {
    @Test void settleAlternateTheWingsShakeAndRecover() {
        var root=BurrowingOwlModel.createBodyLayer().bakeRoot();
        var model=new BurrowingOwlModel(root);
        var body=root.getChild("body");
        var head=body.getChild("neck0").getChild("head");
        var right=BirdBody.feathers(body,1).arm();
        var left=BirdBody.feathers(body,-1).arm();
        var s=new BurrowingOwlRenderState();
        var point=new Vector3f();
        var poses=new PoseStack();
        int changes=0,side=0;
        float low=0,shake=0;
        for(int i=0;i<=2*Act.DUST.ticks;i++) {
            BurrowingOwlRenderer.fill(s,false,0,0,0,Act.DUST,i/2,(i%2)*.5F,false,0,0,false,false,.23F);
            s.ageInTicks=120+i*.5F;
            model.setupAnim(s);
            low=Math.max(low,body.y-BurrowingOwlModel.STAND_Y);
            if(i>=80)shake=Math.max(shake,Math.abs(head.zRot));
            float diff=Math.abs(right.zRot)-Math.abs(left.zRot);
            if(Math.abs(diff)>.25F) {
                int strong=diff>0?1:-1;
                if(strong!=side) {side=strong;changes++;}
            }
            root.visit(poses,(p,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    p.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    assertTrue(point.isFinite()&&point.y<=1.51F,()->path+" below ground "+point.y);
                }
            });
        }
        assertEquals(4,changes);
        assertTrue(low>1.7F&&shake>.2F);
        assertEquals(BurrowingOwlModel.STAND_Y,body.y,.001);
    }

    @Test void noStaleBathUnderAnAlarmChickHuntOrFlight() {
        var s=new BurrowingOwlRenderState();
        for(int i=0;i<=10;i++) {
            BurrowingOwlRenderer.fill(s,false,0,0,0,Act.DUST,24,0,false,0,0,false,false,.5F);
            assertTrue(s.dust>0);
            s.walkAnimationSpeed=i==10?.2F:0;
            BurrowingOwlRenderer.fill(s,i==0,i==1?.5F:0,i==2?.5F:0,i==3?.4F:0,
                    i==4?Act.PREEN:i==5?Act.BOB:Act.DUST,24,0,i==6,i==7?.1F:0,i==8?.3F:0,i==9,false,.5F);
            assertEquals(0F,s.dust);
        }
    }
}
