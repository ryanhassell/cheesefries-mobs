package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.MeerkatRenderState.State;

import static org.junit.jupiter.api.Assertions.*;

class MeerkatForagePoseTests {
    private static Vector3f point(float x,float y,float z,ModelPart... chain) {
        var stack=new PoseStack();
        for(var part:chain)part.translateAndRotate(stack);
        return stack.last().pose().transformPosition(new Vector3f(x,y,z).div(16)).mul(16);
    }

    @Test void threeLiftsBringBothForepawsToTheChinAtTheSameTime() {
        var model=new MeerkatModel(MeerkatModel.createBodyLayer().bakeRoot());
        var s=new MeerkatRenderState();
        s.state=State.EAT;
        var r=model.rootPart();
        var hips=r.getChild("hips");
        var chest=hips.getChild("chest");
        var neck=chest.getChild("neck");
        var head=neck.getChild("head");
        var nose=head.getChild("snout");
        int beats=0;
        float last=0;
        for(int i=0;i<=336;i++) {
            s.peckTicks=i/8F;
            s.ageInTicks=41.57F+s.peckTicks;
            model.setupAnim(s);
            float lift=MeerkatModel.liftFood(s.peckTicks);
            if(lift>.5F&&last<=.5F)beats++;
            assertTrue(Math.abs(lift-last)<.05F);
            last=lift;
            for(int side:new int[]{-1,1}) {
                var arm=chest.getChild(side>0?"leg_fl":"leg_fr");
                var toe=point(0,5,-1,r,hips,chest,arm);
                var chin=point(side, .9F,0,r,hips,chest,neck,head,nose);
                assertTrue(toe.x*side>.33F);
                if(i==64||i==176||i==288)assertTrue(toe.distance(chin)<.32F,"paw "+toe+" chin "+chin);
                if(i%112==0)assertTrue(toe.y>chin.y+.75F);
            }
        }
        assertEquals(3,beats);
        assertEquals(0,MeerkatModel.liftFood(50),.0001F);
    }

    @Test void earsFoldToDigAndOpenDuringLookoutPauses() {
        var model=new MeerkatModel(MeerkatModel.createBodyLayer().bakeRoot());
        var head=model.rootPart().getChild("hips").getChild("chest").getChild("neck").getChild("head");
        var s=new MeerkatRenderState();
        s.individual=0;
        s.state=State.FORAGE;
        for(boolean guarded:new boolean[]{false,true}) {
            s.guarded=guarded;
            s.ageInTicks=14;
            model.setupAnim(s);
            var a=head.getChild("ear_w");
            var b=head.getChild("ear_e");
            assertEquals(-2.8F,a.x,.001);
            assertEquals(2.8F,b.x,.001);
            assertEquals(-.65F,a.xRot,.001);
            assertEquals(a.xRot,b.xRot,.001);
            s.ageInTicks=guarded?72:36;
            model.setupAnim(s);
            assertEquals(-3,a.x,.001);
            assertEquals(3,b.x,.001);
            assertEquals(0,a.xRot,.001);
        }
        assertEquals(State.WALK,MeerkatRenderer.stateFor("IDLE",.3F));
        assertEquals(State.RUN,MeerkatRenderer.stateFor("IDLE",.9F));
    }

    @Test void hiddenBodiesClearTheSurfaceAndPeekingHeadsEmerge() {
        for(boolean pup:new boolean[]{false,true}) {
            var root=(pup?MeerkatModel.createPupLayer():MeerkatModel.createBodyLayer()).bakeRoot();
            var model=new MeerkatModel(root);
            var s=new MeerkatRenderState();
            s.isBaby=pup;
            for(boolean peek:new boolean[]{false,true}) {
                s.sink=peek?.6F:1F;
                s.state=peek?State.PEEK:State.IDLE;
                model.setupAnim(s);
                float[] highest={-100};
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                        float height=24-p.y-16*MeerkatRenderer.sinkBlocks(s.sink,pup);
                        highest[0]=Math.max(highest[0],height);
                    }
                });
                assertTrue(peek?highest[0]>.5F:highest[0]<0,"pup "+pup+" peek "+peek+" height "+highest[0]);
            }
        }
    }
}
