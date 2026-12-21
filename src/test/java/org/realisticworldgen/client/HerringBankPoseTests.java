package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HerringBankPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void dorsalAndNoseLeanIntoEitherTurnRegardlessOfBeatOrSchoolAlarm() {
        var root=HerringModel.createBodyLayer().bakeRoot();
        var body=root.getChild("body");
        var model=new HerringModel(root);
        var state=new HerringRenderState();
        for(int i=0;i<16;i++) for(int side:new int[]{1,-1}) for(int phase=0;phase<24;phase++)
            for(int flee=0;flee<=1;flee++) {
                float yaw=i*22.5F;
                HerringRenderer.fill(state,1,flee,side,true,i/16F);
                state.ageInTicks=phase*.5F;
                model.setupAnim(state);
                var pose=new PoseStack();
                pose.rotateDegrees(Axis.YP,180-yaw);
                pose.scale(-1,-1,1);
                body.translateAndRotate(pose);
                var origin=pose.last().pose().transformPosition(0,0,0,new Vector3f());
                var dorsal=pose.last().pose().transformPosition(0,-2/16F,0,new Vector3f()).sub(origin);
                body.getChild("head").translateAndRotate(pose);
                var nose=pose.last().pose().transformPosition(0,0,-3/16F,new Vector3f()).sub(origin);
                var right=new Vector3f(-(float)Math.cos(Math.toRadians(yaw)),0,-(float)Math.sin(Math.toRadians(yaw)));
                assertTrue(dorsal.dot(right)*side>.065F);
                assertTrue(nose.dot(right)*side>0,()->"nose "+nose+" facing "+yaw+" side "+side);
                assertEquals(HerringRenderer.FLASH_TEXTURE,HerringRenderer.texture(state.flash));
            }
    }

    @Test void reversalAndBeachingClearTheSilverSkinAndTheRoll() {
        var s=new HerringRenderState();
        for(int side:new int[]{1,-1}) {
            HerringRenderer.fill(s,1,0,side,true,.1F);
            assertTrue(HerringModel.pose(s).bodyRoll()*side<-.7F);
            HerringRenderer.fill(s,1,0,0,true,.1F);
            assertEquals(HerringRenderer.TEXTURE,HerringRenderer.texture(s.flash));
            assertTrue(Math.abs(HerringModel.pose(s).bodyRoll())<.03F);
            HerringRenderer.fill(s,1,0,side,false,.1F);
            assertEquals(0,s.turnSide);
            assertEquals(0,s.flash);
            assertEquals(HerringRenderer.TEXTURE,HerringRenderer.texture(s.flash));
            assertTrue(Math.abs(HerringModel.pose(s).bodyRoll())<.03F);
        }
    }

    @Test void forkStaysClearOfTheBedAcrossBothBankDirections() {
        var root=HerringModel.createBodyLayer().bakeRoot();
        var model=new HerringModel(root);
        var s=new HerringRenderState();
        for(int i=0;i<=12;i++) for(int step=-4;step<=4;step++) for(int t=0;t<24;t++) {
            HerringRenderer.fill(s,1,(i%3)*.5F,step*.25F,true,i/12F);
            s.ageInTicks=t*.5F;
            model.setupAnim(s);
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    assertTrue(p.y<=1.501F,()->path+" below the bed at "+p.y);
                }
            });
        }
    }
}
