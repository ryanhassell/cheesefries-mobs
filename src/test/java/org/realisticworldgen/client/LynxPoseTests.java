package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Lynx;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.LynxRenderState.Pose.*;

class LynxPoseTests {
    private static final class Rig {
        final LynxRenderState state=new LynxRenderState();
        final ModelPart root;
        final LynxModel model;
        float ground,pawTop,chin;

        float distanceFromLipToPaw() {
            var paw=new PoseStack();
            var fore=root.getChild("fore_l");
            fore.translateAndRotate(paw);
            fore.getChild("forepaw_l").translateAndRotate(paw);
            var lip=new PoseStack();
            var head=root.getChild("head");
            head.translateAndRotate(lip);
            head.getChild("muzzle").translateAndRotate(lip);
            var point=state.baby?new Vector3f(.75F,.5F,-.5F):new Vector3f(1,1.4F,-1.7F);
            lip.last().pose().transformPosition(point.div(16));
            paw.last().pose().invert().transformPosition(point).mul(16);
            float y=state.baby?2:5;
            return point.distance(Math.clamp(point.x,state.baby?-.5F:-1.2F,state.baby?1.5F:1.8F),
                    Math.clamp(point.y,y,y+(state.baby?1:2)),Math.clamp(point.z,state.baby?-1F:-2F,state.baby?2F:1F));
        }

        Rig(boolean kitten) {
            root=(kitten?LynxModel.createKittenLayer():LynxModel.createBodyLayer()).bakeRoot();
            model=new LynxModel(root);
            state.isBaby=state.baby=kitten;
        }

        void pose(LynxRenderState.Pose from,LynxRenderState.Pose to,float time,float blend) {
            state.ageInTicks=time;
            state.pose=to;
            model.pose(state,from,blend,time);
            pawTop=100;
            ground=chin=-100;
            var point=new Vector3f();
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons) for(var corner:face.vertices()) {
                    pose.pose().transformPosition(corner.worldX(),corner.worldY(),corner.worldZ(),point).mul(16);
                    ground=Math.max(ground,point.y);
                    if(path.endsWith("/forepaw_l")) pawTop=Math.min(pawTop,point.y);
                    if(path.endsWith("/muzzle")) chin=Math.max(chin,point.y);
                }
            });
        }
    }

    @Test void pawsStayPlantedThroughoutBothDirectionsOfTheBlend() {
        for(boolean kitten:new boolean[]{false,true}) {
            var rig=new Rig(kitten);
            for(var target:new LynxRenderState.Pose[]{REST,SLEEP,EAT,GROOM}) {
                for(int i=0;i<=28;i++) {
                    rig.pose(IDLE,target,i*.25F,i/28F);
                    assertEquals(24F,rig.ground,.05F,"settling "+target+" at "+i);
                    rig.pose(target,IDLE,20+i*.25F,i/28F);
                    assertEquals(24F,rig.ground,.05F,"leaving "+target+" at "+i);
                }
            }
        }
    }

    @Test void kittenCheeksAndNoseClearTheFloorWhileSleepingAndEating() {
        var rig=new Rig(true);
        for(var pose:new LynxRenderState.Pose[]{SLEEP,EAT}) for(int i=0;i<40;i++) {
            rig.pose(pose,pose,i,1);
            assertEquals(24F,rig.ground,.05F,pose.name());
        }
    }

    @Test void groomingBringsThePawUnderTheChinWithoutPushingThroughIt() {
        for(boolean kitten:new boolean[]{false,true}) {
            var rig=new Rig(kitten);
            float nearest=100;
            for(int i=0;i<40;i++) {
                rig.pose(GROOM,GROOM,i,1);
                float gap=rig.pawTop-rig.chin;
                assertTrue(gap>=-.25F,"forepaw inside muzzle by "+(-gap));
                nearest=Math.min(nearest,rig.distanceFromLipToPaw());
            }
            assertTrue(nearest<.35F,"missed lip by "+nearest+" kitten="+kitten);
        }
    }

    private static LynxRenderState frame(UUID id,float age,boolean walk) {
        var state=new LynxRenderState();
        state.isBaby=true;
        state.ageInTicks=age;
        state.walkAnimationPos=age*.67F;
        state.walkAnimationSpeed=walk?.44F:0;
        // Same cosmetic phase as Lynx.individual, without initializing the Minecraft entity registries.
        float phase=(id.getLeastSignificantBits()&0xffff)/65535F;
        LynxRenderer.fill(state,walk?Lynx.Work.IDLE:Lynx.Work.CROUCH,false,true,phase,state.walkAnimationSpeed,id);
        return state;
    }

    @Test void kittensWithTheSamePhaseKeepSeparatePoseHistory() {
        var a=UUID.fromString("00000000-0000-4000-8000-000000001234");
        var b=UUID.fromString("00000000-0000-4000-8000-000000011234");
        assertEquals(frame(a,0,false).individual,frame(b,0,true).individual);
        for(boolean reverse:new boolean[]{false,true}) {
            var shared=new Rig(true);
            var first=new Rig(true);
            var second=new Rig(true);
            for(int age=100;age<130;age++) for(int slot=0;slot<2;slot++) {
                boolean left=(slot==0)!=reverse;
                var alone=left?first:second;
                var state=frame(left?a:b,age,left==(age>=120));
                shared.model.setupAnim(state);
                alone.model.setupAnim(state);
                var expected=alone.root.getAllParts();
                var actual=shared.root.getAllParts();
                for(int i=0;i<expected.size();i++)
                    assertEquals(expected.get(i).storePose(),actual.get(i).storePose(),"tick "+age+" part "+i);
            }
        }
    }

    @Test void kittenHistoryKeepsTheLast48AndResetsOnAgeRewind() {
        var shared=new Rig(true);
        var body=shared.root.getChild("body");
        for(int i=0;i<48;i++)shared.model.setupAnim(frame(new UUID(i,0x1234),100,false));
        // Refresh the oldest entry before adding number 49. Entry one must be evicted instead.
        shared.model.setupAnim(frame(new UUID(0,0x1234),101,false));
        shared.model.setupAnim(frame(new UUID(48,0x1234),101,false));
        shared.model.setupAnim(frame(new UUID(0,0x1234),102,true));
        float blending=body.y;
        var evicted=frame(new UUID(1,0x1234),102,true);
        var fresh=new Rig(true);
        fresh.model.setupAnim(evicted);
        shared.model.setupAnim(evicted);
        assertNotEquals(fresh.root.getChild("body").y,blending,"recent kitten still eases from crouch");
        assertEquals(fresh.root.getChild("body").y,body.y,"evicted kitten starts in walk");
        var reset=frame(new UUID(0,0x1234),2,true);
        fresh.model.setupAnim(reset);
        shared.model.setupAnim(reset);
        assertEquals(fresh.root.getChild("body").y,body.y,"reloaded kitten starts in walk");
    }
}
