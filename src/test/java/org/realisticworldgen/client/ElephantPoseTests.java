package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.ElephantRenderState.Pose.*;

class ElephantPoseTests {
    private static ModelPart root(boolean calf) {
        return (calf?ElephantModel.createCalfLayer():ElephantModel.createBodyLayer()).bakeRoot();
    }

    /** Tip centre in head space, compared to the underside of this rig's own lip. */
    private static void atLip(ModelPart root,boolean calf) {
        var head=root.getChild("head");
        var lip=head.getChild("lip");
        var stack=new PoseStack();
        var part=head;
        for(String joint:new String[]{"tr1","tr2","tr3"}) {
            part=part.getChild(joint);
            part.translateAndRotate(stack);
        }
        var tip=stack.last().pose().transformPosition(new Vector3f(0,(calf?3F:9F)/16,0)).mul(16);
        assertEquals(lip.y+(calf?1:1.5F),tip.y,.4F,"trunk through cheek");
        assertEquals(lip.z,tip.z,calf?1F:2.5F,"missed mouth");
    }

    private static float lowest(ModelPart root,String suffix) {
        float[] low={Float.NEGATIVE_INFINITY};
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            if(!path.endsWith(suffix)) return;
            for(float x:new float[]{cube.minX,cube.maxX}) for(float y:new float[]{cube.minY,cube.maxY})
                for(float z:new float[]{cube.minZ,cube.maxZ})
                    low[0]=Math.max(low[0],pose.pose().transformPosition(new Vector3f(x/16,y/16,z/16)).y*16);
        });
        return low[0];
    }

    @Test void drinkingKeepsTheTrunkAtTheLip() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=root(calf);
            var model=new ElephantModel(root);
            var state=new ElephantRenderState();
            state.isBaby=calf;
            state.pose=DRINK;
            for(int tick=0;tick<60;tick+=3) {
                state.ageInTicks=tick;
                model.setupAnim(state);
                atLip(root,calf);
            }
        }
    }

    @Test void browsingReachesGroundThenReturnsToTheMouth() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=root(calf);
            var model=new ElephantModel(root);
            var state=new ElephantRenderState();
            state.isBaby=calf;
            state.pose=BROWSE;
            state.individual=0;
            for(int step=0;step<=80;step++) {
                state.ageInTicks=(float)((1.5+step/40.0)*Math.PI/.09);
                model.setupAnim(state);
                float bottom=lowest(root,"/tr3");
                assertTrue(bottom<=24.01F,"trunk underground at "+bottom);
                if(step==0||step==80) assertTrue(bottom>=23.5F,"reach too short");
                if(step==40) atLip(root,calf);
            }
        }
    }

    @Test void sleepersRestTrunksAndFeetOnTheGroundThroughEachBreath() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=root(calf);
            var model=new ElephantModel(root);
            var state=new ElephantRenderState();
            state.isBaby=calf;
            state.pose=SLEEP;
            for(int tick=0;tick<=140;tick+=4) {
                state.ageInTicks=tick;
                model.setupAnim(state);
                float tip=lowest(root,"/tr3");
                assertTrue(tip>=23.75F&&tip<=24.01F,"sleeping tip at "+tip);
                assertEquals(24F,lowest(root,""),.02F,"foot through ground");
            }
        }
    }
}
