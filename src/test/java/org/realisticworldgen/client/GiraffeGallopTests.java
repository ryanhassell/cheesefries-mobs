package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Giraffe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GiraffeGallopTests {
    @Test void hindLegsStayInsideThePitchedTorsoDuringGallop() {
        for(boolean calf:new boolean[]{false,true}) {
            ModelPart root=GiraffeModel.createBodyLayer().bakeRoot();
            GiraffeModel model=new GiraffeModel(root,calf);
            var state=new GiraffeRenderState();
            state.isBaby=calf;
            state.work=Giraffe.Work.GALLOP;
            state.walkAnimationSpeed=1;
            float stride=GiraffeModel.forCalf(GiraffeModel.GALLOP,calf).stride();
            // Pitch and stride have different periods. Include toe-off at .33 of the first stride.
            for(int i=0;i<500;i++) {
                state.walkAnimationPos=BabyWalk.vanilla(stride*(i/100F),calf);
                model.setupAnim(state);
                var stack=new PoseStack();
                root.translateAndRotate(stack);
                root.getChild("body").translateAndRotate(stack);
                var toBody=new Matrix4f(stack.last().pose()).invert();
                int[] joined={0};
                var p=new Vector3f();
                root.visit(new PoseStack(),(pose,path,index,box)->{
                    if(!path.equals("/leg_hr")&&!path.equals("/leg_hl")) return;
                    for(var face:box.polygons) for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                        toBody.transformPosition(p).mul(16);
                        if(Math.abs(p.x)<6 && Math.abs(p.y)<6 && Math.abs(p.z)<11) {
                            joined[0]++;
                            return;
                        }
                    }
                });
                assertEquals(2,joined[0],"calf="+calf+" pos="+state.walkAnimationPos);
            }
        }
    }

    @Test void steadyGallopDoesNotJoltAtToeOff() {
        for(boolean calf:new boolean[]{false,true}) {
            ModelPart root=GiraffeModel.createBodyLayer().bakeRoot();
            var model=new GiraffeModel(root,calf);
            var state=new GiraffeRenderState();
            state.isBaby=calf;
            state.work=Giraffe.Work.GALLOP;
            state.walkAnimationSpeed=1;
            float last=0,step=0;
            // Three frames per tick at full stride. No half-texel hop straight back
            // on the next frame, measured in the rig's own units before calf scaling.
            for(int i=0;i<360;i++) {
                state.walkAnimationPos=BabyWalk.vanilla(i/3F,calf);
                model.setupAnim(state);
                float y=root.getChild("body").y;
                float dy=y-last;
                if(i>=2&&dy*step<0) assertTrue(Math.min(Math.abs(dy),Math.abs(step))<.5F,
                        "calf="+calf+" pos="+state.walkAnimationPos+" steps="+step+","+dy);
                last=y;
                step=dy;
            }
        }
    }
}
