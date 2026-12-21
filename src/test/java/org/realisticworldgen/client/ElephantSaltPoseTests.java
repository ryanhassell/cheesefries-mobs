package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Elephant;
import org.realisticworldgen.fabric.fauna.ElephantSaltGoal;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.ElephantRenderState.Pose.*;

class ElephantSaltPoseTests {
    @Test void bothTusksRakeTogetherWhileTheTrunkClearsTheWallAndFloor() {
        var root=ElephantModel.createBodyLayer().bakeRoot();
        var model=new ElephantModel(root);
        var s=new ElephantRenderState();
        s.pose=SALT;
        var stack=new PoseStack();
        var point=new Vector3f();
        for(float scale:new float[]{1,1.15F})for(float error:new float[]{-.06F,0,.06F}) {
            s.scale=scale;
            var contact=new Vector3f(-3.2F*scale-error,ElephantSaltGoal.TUSK_HEIGHT*scale/16F,0);
            float top=0;
            for(int step=0;step<=4*ElephantSaltGoal.DURATION;step++) {
                s.ageInTicks=step*.25F;
                s.salt(step/4,(step%4)*.25F,contact);
                model.setupAnim(s);
                float[] reach={0,0,0,0,0};
                root.visit(stack,(pose,path,index,cube)->{
                    boolean trunk=path.contains("/tr");
                    if(!trunk&&!path.contains("/tusk"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point).mul(16);
                        int part=trunk?2:path.endsWith("tusk_l")?0:1;
                        reach[part]=Math.max(reach[part],-point.z);
                        reach[3]=Math.max(reach[3],point.y);
                        if(!trunk)reach[4]=Math.max(reach[4],24-point.y);
                    }
                });
                assertTrue(reach[3]<=24.01F,"trunk crossed floor");
                assertTrue(reach[2]<s.saltReach-1,"trunk touched wall");
                for(int tusk=0;tusk<2;tusk++) {
                    float gap=s.saltReach-reach[tusk];
                    assertTrue(gap>=-.01F,"wall penetration "+gap+" at "+s.saltTime);
                    if(s.saltTime==ElephantSaltGoal.FIRST||s.saltTime==ElephantSaltGoal.SECOND)
                        assertEquals(0,gap,.25F,"tip missed pulse");
                    if(s.saltTime==22)assertTrue(gap>1.5F,"tusks never pulled away");
                }
                if(s.saltTime==13||s.saltTime==25)top=reach[4];
                if(s.saltTime==19||s.saltTime==31)assertTrue(top-reach[4]>6,"short downstroke");
                if(s.saltTime==49)assertEquals(root.getChild("head").getChild("lip").y+1.5F,tip(root).y,.4F);
            }
        }
    }

    @Test void bothSizesTouchTheExposedSurfaceAtTheTwoParticleBeats() {
        var root=ElephantModel.createBodyLayer().bakeRoot();
        var model=new ElephantModel(root);
        var state=new ElephantRenderState();
        state.pose=SALT;
        var stack=new PoseStack();
        var point=new Vector3f();
        for(float scale:new float[]{1F,1.15F}) for(float height:new float[]{0,.125F,.25F,.375F,.5F,1.5F})
            for(float error:new float[]{-.25F,0,.25F}) {
                state.scale=scale;
                float reach=(height==0?2.7F:height<=.5F?3.31F:3.4F)*scale+error;
                var target=new Vector3f(-reach,height,0);
                for(int step=0;step<=2*ElephantSaltGoal.DURATION;step++) {
                    state.bodyRot=76F;
                    state.ageInTicks=step*.5F;
                    state.salt(step/2,step%2*.5F,target);
                    model.setupAnim(state);
                    float[] depth={-100,-100,-100};
                    root.visit(stack,(pose,path,index,cube)->{
                        if(!path.contains("/tr")&&!path.contains("tusk")) return;
                        for(var face:cube.polygons) for(var v:face.vertices()) {
                            pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point).mul(16);
                            depth[0]=Math.max(depth[0],point.y);
                            float penetration=height==0?point.y-24:-point.z-state.saltReach;
                            depth[1]=Math.max(depth[1],penetration);
                            if(path.endsWith("/tr3")) depth[2]=Math.max(depth[2],penetration);
                        }
                    });
                    assertTrue(depth[0]<=24.01F,"trunk below floor");
                    assertTrue(depth[1]<=.02F,"tusk or trunk through salt");
                    if(state.saltTime==ElephantSaltGoal.FIRST||state.saltTime==ElephantSaltGoal.SECOND) {
                        assertEquals(90F,state.bodyRot,.01F);
                        assertEquals(0,depth[2],.5F,"tip missed salt");
                    }
                    if(state.saltTime==(ElephantSaltGoal.FIRST+ElephantSaltGoal.SECOND)/2F)
                        assertTrue(depth[2]<-1F,"no lift between touches");
                }
            }
    }

    private static Vector3f tip(ModelPart root) {
        var stack=new PoseStack();
        var part=root.getChild("head");
        for(var joint:new String[]{"tr1","tr2","tr3"}) {
            part=part.getChild(joint);
            part.translateAndRotate(stack);
        }
        return stack.last().pose().transformPosition(0,9/16F,0,new Vector3f()).mul(16);
    }

    @Test void returnsToTheLipAndMatchesIdleAtBothEnds() {
        var root=ElephantModel.createBodyLayer().bakeRoot();
        var model=new ElephantModel(root);
        var state=new ElephantRenderState();
        state.scale=1;
        for(int t:new int[]{0,49,ElephantSaltGoal.DURATION}) {
            state.ageInTicks=t;
            state.pose=SALT;
            state.salt(t,0,new Vector3f(3.4F,1.5F,0));
            model.setupAnim(state);
            var nose=tip(root);
            if(t==49) {
                var lip=root.getChild("head").getChild("lip");
                assertEquals(lip.y+1.5F,nose.y,.4F);
                assertEquals(lip.z,nose.z,2.5F);
            } else {
                state.pose=IDLE;
                model.setupAnim(state);
                assertEquals(0,tip(root).distance(nose),.001F);
            }
        }
    }

    @Test void staleContactAndCalvesStayIdleAndOrdinalsMatch() {
        for(var work:Elephant.Work.values()) assertEquals(work.name(),ElephantRenderState.Pose.values()[work.ordinal()].name());
        var s=new ElephantRenderState();
        s.scale=1;
        s.pose=SALT;
        s.salt(-1,.2F,new Vector3f());
        assertEquals(IDLE,s.pose);
        s.pose=SALT;
        s.isBaby=true;
        s.salt(16,0,new Vector3f(3.4F,1.5F,0));
        assertEquals(IDLE,s.pose);
    }
}
