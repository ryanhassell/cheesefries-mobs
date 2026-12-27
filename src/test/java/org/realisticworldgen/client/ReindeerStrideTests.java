package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.WalkAnimationState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReindeerStrideTests {
    @Test void calfHoovesHoldTheirGround() {checkGaits(true);}
    @Test void adultHoovesHoldTheirGround() {checkGaits(false);}

    @Test void towingKeepsContactEvenAboveTheVanillaWalkSpeedCap() {
        check(false,.1875F,false,ReindeerModel.TROT.ground(),true);
        check(false,.29F,false,ReindeerModel.TROT.ground(),true);
        check(false,.48F,false,ReindeerModel.GALLOP.ground(),true);
    }

    @Test void backingTheSleighReversesTheStepsAndRelaxesTheHarness() {
        check(false,-.0625F,false,ReindeerModel.WALK.ground(),true);
        check(false,-.09F,false,ReindeerModel.ground(ReindeerModel.trot(.36F),0),true);
    }

    private static void checkGaits(boolean calf) {
        check(calf,.0625F,false,ReindeerModel.WALK.ground(),false);
        check(calf,.1875F,false,ReindeerModel.TROT.ground(),false);
        check(calf,.23F,true,ReindeerModel.GALLOP.ground(),false);
    }

    // Detect stance from the lowest corner of the baked hoof, independently of the gait clock.
    private static void check(boolean calf,float blocksPerTick,boolean running,float stride,boolean towing) {
        var root=(calf?ReindeerModel.createCalfLayer():ReindeerModel.createBodyLayer()).bakeRoot();
        var model=new ReindeerModel(root,calf);
        var state=new ReindeerRenderState();
        var clock=new ReindeerRenderer.Stride();
        state.isBaby=calf;
        state.antlered=!calf;
        state.individual=.27F;
        state.bodyRot=blocksPerTick<0?90:0;
        float scale=calf?ReindeerRenderer.CALF:1;
        var walk=new WalkAnimationState();
        float speed=Math.min(1,Math.abs(blocksPerTick)*4);
        for(int t=0;t<40;t++) {
            walk.update(speed,.4F,calf?3:1);
            if(towing) {
                state.ageInTicks=t;
                state.walkAnimationSpeed=walk.speed();
                state.x=blocksPerTick<0?-(t-40)*blocksPerTick:0;
                state.z=blocksPerTick>0?(t-40)*blocksPerTick:0;
                state.run=0;
                clock.advance(state,true);
            }
        }
        var pose=new PoseStack();
        var point=new Vector3f();
        var feet=new Contact[]{new Contact(),new Contact(),new Contact(),new Contact()};
        var near=new Contact[]{new Contact(),new Contact(),new Contact(),new Contact()};
        int ticks=128;
        for(int tick=0;tick<ticks;tick++) {
            walk.update(speed,.4F,calf?3:1);
            for(int frame=0;frame<8;frame++) {
                float partial=frame/8F;
                state.ageInTicks=40+tick+partial;
                state.walkAnimationPos=walk.position(partial);
                state.walkAnimationSpeed=walk.speed(partial);
                float travel=(tick+partial)*blocksPerTick*16;
                state.x=blocksPerTick<0?-travel/16:0;
                state.z=blocksPerTick>0?travel/16:0;
                state.run=running?1:0;
                if(towing)clock.advance(state,true);
                model.setupAnim(state);
                if(towing) {
                    assertEquals(blocksPerTick>0?1:0,state.pull);
                    if(blocksPerTick>0)assertTrue(root.getChild("body").xRot>0);
                }
                root.visit(pose,(p,path,index,c)->{
                    if(!path.startsWith("/body/leg"))return;
                    int i=path.charAt(path.length()-1)-'0';
                    assertEquals(0,index);
                    var matrix=p.pose();
                    float lowest=Float.NEGATIVE_INFINITY;
                    for(int corner=0;corner<4;corner++) {
                        float x=(corner&1)==0?c.minX:c.maxX;
                        float z=(corner&2)==0?c.minZ:c.maxZ;
                        matrix.transformPosition(x/16,c.maxY/16,z/16,point);
                        lowest=Math.max(lowest,point.y*16);
                    }
                    matrix.transformPosition((c.minX+c.maxX)/32,c.maxY/16,(c.minZ+c.maxZ)/32,point);
                    float height=(24-lowest)*scale;
                    float x=point.x*16*scale,z=point.z*16*scale-travel;
                    feet[i].sample(Math.abs(travel),height,x,z,false);
                    near[i].sample(Math.abs(travel),height,x,z,true);
                });
            }
        }
        // One touchdown per leg and cycle. Allow partial strides at both endpoints.
        float cycles=ticks*Math.abs(blocksPerTick)*16/(stride*scale);
        for(var foot:feet)assertEquals(cycles,foot.completed,2);
        for(var foot:near)assertEquals(cycles,foot.completed,2);
    }

    @Test void changingGaitDoesNotRewindAccumulatedDistance() {
        var clock=new ReindeerRenderer.Stride();
        var state=new ReindeerRenderState();
        var root=ReindeerModel.createBodyLayer().bakeRoot();
        var model=new ReindeerModel(root);
        var body=root.getChild("body");
        var feet=new Contact[]{new Contact(),new Contact(),new Contact(),new Contact()};
        var point=new Vector3f();
        var pose=new PoseStack();
        state.walkAnimationPos=4100;
        state.individual=.92F;
        float previous=state.individual;
        for(int i=0;i<320;i++) {
            state.ageInTicks=i/8F;
            state.walkAnimationSpeed=Math.min(1,i/96F);
            state.run=Math.clamp((i-100)/80F,0,1);
            state.z+=state.walkAnimationSpeed/32;
            clock.advance(state,true);
            float delta=state.stridePhase-previous;
            if(delta<0)delta++;
            assertTrue(delta>=0&&delta<.05F);
            previous=state.stridePhase;
            model.setupAnim(state);
            if(i<8)continue;
            pose.pushPose();
            body.translateAndRotate(pose);
            float travel=(float)state.z*16;
            for(int j=0;j<4;j++) {
                pose.pushPose();
                var leg=body.getChild("leg"+j);
                leg.translateAndRotate(pose);
                var m=pose.last().pose();
                m.transformPosition(0,12F/16,0,point);
                float edge=2*Math.abs(m.m21())+(j<2?1.5F:2)*Math.abs(m.m01());
                feet[j].sample(travel,24-point.y*16-edge,point.x*16,point.z*16-travel,false);
                pose.popPose();
            }
            pose.popPose();
        }
        for(var foot:feet)assertTrue(foot.completed>=5);
        assertEquals(1,state.pull);
        for(int i=0;i<6;i++) {
            state.ageInTicks++;
            clock.advance(state,false);
            assertEquals(previous,state.stridePhase);
        }
        assertEquals(0,state.pull);
    }

    @Test void feedingAndAlertUseEachRigsAuthoredAngles() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?ReindeerModel.createCalfLayer():ReindeerModel.createBodyLayer()).bakeRoot();
            var model=new ReindeerModel(root,calf);
            var neck=root.getChild("body").getChild("neck");
            var head=neck.getChild("head");
            var state=new ReindeerRenderState();
            state.isBaby=calf;
            state.dig=1;
            state.antlered=false;
            state.xRot=22;
            for(int tick=0;tick<96;tick++) {
                state.ageInTicks=tick;
                model.setupAnim(state);
                assertEquals(calf?60:62,neck.xRot*Mth.RAD_TO_DEG,.001F);
                assertEquals(calf?14:18,head.xRot*Mth.RAD_TO_DEG,.001F);
                assertEquals(calf?5:4,head.getChild("muzzle").xRot*Mth.RAD_TO_DEG,.001F);
                float clearance=muzzleClearance(root);
                assertTrue(clearance>=-.005F&&clearance<1,()->"Muzzle height "+clearance);
                checkPawClearance(root,calf);
            }
            assertEquals(!calf,head.hasChild("antler_right"));
            if(!calf)assertFalse(head.getChild("antler_right").visible);
            state.antlered=true;
            state.dig=0;
            state.xRot=0;
            state.alert=1;
            model.setupAnim(state);
            assertEquals(calf?-49:-44,neck.xRot*Mth.RAD_TO_DEG,.001F);
            assertEquals(calf?47:37,head.xRot*Mth.RAD_TO_DEG,.001F);
            if(!calf)assertTrue(head.getChild("antler_right").visible);
        }
    }

    private static void checkPawClearance(ModelPart root,boolean calf) {
        var pose=new PoseStack();
        var body=root.getChild("body");
        body.translateAndRotate(pose);
        body.getChild("leg1").translateAndRotate(pose);
        var inverse=new Matrix4f(pose.last().pose()).invert();
        var point=new Vector3f();
        root.visit(new PoseStack(),(p,path,index,c)->{
            if(!path.endsWith("/head")&&!path.endsWith("/muzzle"))return;
            var relative=inverse.mul(p.pose(),new Matrix4f());
            float z=Float.NEGATIVE_INFINITY;
            for(int i=0;i<8;i++) {
                relative.transformPosition(((i&1)==0?c.minX:c.maxX)/16,
                        ((i&2)==0?c.minY:c.maxY)/16,((i&4)==0?c.minZ:c.maxZ)/16,point);
                z=Math.max(z,point.z*16);
            }
            float depth=calf?1.5F:2F;
            assertTrue(z<=-depth,path+" crosses the paw by "+(depth+z));
        });
    }

    private static float muzzleClearance(ModelPart root) {
        float[] clearance={Float.POSITIVE_INFINITY};
        var point=new Vector3f();
        root.visit(new PoseStack(),(pose,path,index,c)->{
            if(!path.endsWith("/muzzle"))return;
            for(int i=0;i<8;i++) {
                pose.pose().transformPosition(((i&1)==0?c.minX:c.maxX)/16,
                        ((i&2)==0?c.minY:c.maxY)/16,((i&4)==0?c.minZ:c.maxZ)/16,point);
                clearance[0]=Math.min(clearance[0],24-point.y*16);
            }
        });
        return clearance[0];
    }

    private static final class Contact {
        boolean down;
        int completed;
        float start,last,min,max,x0;

        void sample(float distance,float height,float x,float z,boolean near) {
            assertTrue(height>=-.005F,()->"Hoof below floor by "+(-height));
            if(height>(near?.25F:.0001F)) {
                if(down&&last-start>1.5F) {
                    float limit=near?(last-start)*.25F+.05F:.01F;
                    assertTrue(max-min<limit,()->"Planted hoof moved "+(max-min)+" units, limit "+limit);
                    completed++;
                }
                down=false;
                return;
            }
            if(!down) {
                start=distance;
                min=max=z;
                x0=x;
                down=true;
            }
            assertEquals(x0,x,.005F);
            last=distance;
            min=Math.min(min,z);
            max=Math.max(max,z);
        }
    }
}
