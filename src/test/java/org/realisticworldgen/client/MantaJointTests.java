package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.MantaRay;
import org.realisticworldgen.fabric.fauna.MantaRay.State;

import static org.junit.jupiter.api.Assertions.*;

class MantaJointTests {
    @Test void jawOpensWithoutLeavingTheBody() {
        for(boolean pup:new boolean[]{false,true}) {
            var root=(pup?MantaRayModel.createPupLayer():MantaRayModel.createBodyLayer()).bakeRoot();
            var model=new MantaRayModel(root);
            var core=root.getChild("core");
            var jaw=core.getChild("jaw");
            var underside=new Vector3f();
            core.visit(new PoseStack(),(part,path,index,cube)->{
                if(path.isEmpty()&&index==0) underside.set(0,cube.maxY,cube.minZ);
            });
            var s=new MantaRayRenderState();
            s.pup=s.isBaby=pup;
            for(var state:new State[]{State.FEED,State.LOOP,State.STRANDED,State.IDLE}) {
                s.state=state;
                for(int step=10;step>=0;step--) {
                    s.pose=MantaRayModel.target(state);
                    s.pose[MantaRayModel.JAW]*=step/10F;
                    s.ageInTicks=s.stateAge=step*2.5F;
                    model.setupAnim(s);
                    // Measure the rear and front edges in core space, independent of the flip.
                    var hinge=new Vector3f();
                    var lip=new Vector3f();
                    jaw.visit(new PoseStack(),(part,path,index,cube)->{
                        part.pose().transformPosition(0,cube.minY/16,cube.maxZ/16,hinge).mul(16);
                        part.pose().transformPosition(0,cube.minY/16,cube.minZ/16,lip).mul(16);
                    });
                    String frame=state+" pup="+pup+" step="+step;
                    assertTrue(hinge.z>=underside.z&&hinge.y<=underside.y+.0001F,frame+" gap="+(hinge.y-underside.y));
                    if(s.pose[MantaRayModel.JAW]==1) assertTrue(lip.y>underside.y+1,frame+" mouth closed");
                }
            }
        }
    }

    private static Vector3f tailTip(ModelPart core) {
        var stack=new PoseStack();
        core.translateAndRotate(stack);
        var tail=core.getChild("tail");
        tail.translateAndRotate(stack);
        var tip=new Vector3f();
        tail.getChild("tail_whip").visit(stack,(part,path,index,cube)->
                part.pose().transformPosition(0,0,cube.maxZ/16,tip));
        return tip;
    }

    @Test void tailTrailsTheFlipAndSettlesBeforeEveryPossibleExit() {
        for(boolean pup:new boolean[]{false,true}) {
            var root=(pup?MantaRayModel.createPupLayer():MantaRayModel.createBodyLayer()).bakeRoot();
            var model=new MantaRayModel(root);
            var core=root.getChild("core");
            var tail=core.getChild("tail");
            var s=new MantaRayRenderState();
            s.pup=s.isBaby=pup;
            // Hold the eased pose and beat fixed to isolate the flip at the LOOP to FEED boundary.
            s.pose=MantaRayModel.target(State.LOOP);
            s.beat=.37F;
            s.state=State.FEED;
            model.setupAnim(s);
            float neutral=tail.xRot;
            var level=tailTip(core);
            s.state=State.LOOP;
            s.stateAge=MantaRay.LOOP_MIN/2F;
            model.setupAnim(s);
            assertTrue(tail.xRot<neutral-1F,"tail should trail the body mid-flip");
            for(int end=MantaRay.LOOP_MIN;end<=MantaRay.LOOP_MAX;end++) {
                s.stateAge=end-.001F;
                model.setupAnim(s);
                String frame="pup="+pup+" end="+end;
                assertEquals(neutral,tail.xRot,.001F,frame);
                assertTrue(level.distance(tailTip(core))<.001F,frame);
            }
        }
    }
}
