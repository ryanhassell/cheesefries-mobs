package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OtterPupTests {
    private static float lowest(ModelPart root,String part) {
        float[] bottom={-100};
        root.visit(new PoseStack(),(pose,path,i,cube)->{
            if(!path.endsWith(part))return;
            for(var face:cube.polygons)for(var v:face.vertices()){
                var point=new Vector3f(v.worldX(),v.worldY(),v.worldZ());
                pose.pose().transformPosition(point);
                bottom[0]=Math.max(bottom[0],point.y()*16);
            }
        });
        assertTrue(bottom[0]>0,part);
        return bottom[0];
    }

    @Test void fourPawsGroundedAtRestAndChestDropsOntoSlide() {
        var root=RiverOtterPupModel.createBodyLayer().bakeRoot();
        var model=new RiverOtterPupModel(root);
        var s=new RiverOtterRenderState();
        s.isBaby=true;
        model.setupAnim(s);
        assertEquals(.5F,model.body.xScale,.001F);
        for(char foot='a';foot<='d';foot++)assertEquals(24,lowest(root,"pad_"+foot),.001);
        s.slide=1;
        model.setupAnim(s);
        assertEquals(24,lowest(root,"rump"),.04);
        assertTrue(lowest(root,"muzzle")<22);
        assertTrue(lowest(root,"")<24.2);
        for(int i=0;i<=40;i++) {
            s.slide=i/40F;
            s.ageInTicks=i;
            model.setupAnim(s);
            float low=lowest(root,"");
            assertTrue(low<24.2F,"slide "+s.slide+" depth "+low);
        }
        s.slide=0;
        model.setupAnim(s);
        assertEquals(24,lowest(root,"pad_a"),.001);
    }

    @Test void websAlternateDuringSwimAndFeetLiftDuringBound() {
        var root=RiverOtterPupModel.createBodyLayer().bakeRoot();
        var model=new RiverOtterPupModel(root);
        var s=new RiverOtterRenderState();
        s.isBaby=true;
        var a=model.body.getChild("fore_l");
        var b=model.body.getChild("fore_r");
        float min=1,max=-1,highest=24,depth=0;
        for(int i=0;i<64;i++) {
            s.swim=1;
            s.ageInTicks=i;
            model.setupAnim(s);
            min=Math.min(min,a.xRot-b.xRot);
            max=Math.max(max,a.xRot-b.xRot);
            s.swim=0;
            s.walkAnimationPos=BabyWalk.vanilla(i/64F,true);
            s.walkAnimationSpeed=.15F;
            model.setupAnim(s);
            highest=Math.min(highest,lowest(root,"pad_b"));
            depth=Math.max(depth,lowest(root,""));
        }
        assertTrue(min < -1 && max > 1);
        assertTrue(highest<23.6,Float.toString(highest));
        assertTrue(depth<24.25,Float.toString(depth));
    }

    @Test void catchMovesWithMuzzleThroughDiveAndChew() {
        var root=RiverOtterPupModel.createBodyLayer().bakeRoot();
        var model=new RiverOtterPupModel(root);
        var s=new RiverOtterRenderState();
        s.isBaby=true;
        s.swim=1;
        s.doing=org.realisticworldgen.fabric.mob.MobBehaviour.Doing.BROWSE;
        var grip=HeldMeat.OTTER_PUP;
        for(int i=0;i<=40;i++) {
            s.phase=i/40F;
            s.xRot=55-i*2.75F;
            s.ageInTicks=i;
            model.setupAnim(s);
            var stack=new PoseStack();
            for(var p:model.toMouth())p.translateAndRotate(stack);
            var fish=stack.last().pose().transformPosition(new Vector3f(grip.x(),grip.y(),grip.z()).div(16));
            var lip=new Vector3f();
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                if(path.endsWith("/muzzle"))pose.pose().transformPosition(lip.set(0,1.73F,-2.8F).div(16));
            });
            assertTrue(lip.distance(fish)<.02F);
        }
    }
}
