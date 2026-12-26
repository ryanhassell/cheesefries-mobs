package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CrocodileBankPoseTests {
    @Test void hatchlingFeetMeetTheBellyAndBankThroughoutGape() {
        var root=CrocodileModel.createHatchlingLayer().bakeRoot();
        var model=new CrocodileModel(root);
        var state=new CrocodileRenderState();
        state.isBaby=state.hatchling=true;
        var torso=root.getChild("torso");
        var body=new ModelPart.Cube[1];
        torso.visit(new PoseStack(),(pose,path,i,cube)->{if(path.isEmpty())body[0]=cube;});
        var feet=new String[]{"fl","fr","hl","hr"};
        float[] restX=new float[4];
        for(int i=0;i<4;i++)restX[i]=torso.getChild(feet[i]).x;
        for(int tick=-1;tick<=60;tick++) {
            state.pose=tick<0?CrocodileRenderState.Pose.BASK:CrocodileRenderState.Pose.GAPE;
            state.ageInTicks=1200+tick;
            model.setupAnim(state);
            for(String foot:feet)checkFoot(torso,body[0],foot);
        }
        state.pose=CrocodileRenderState.Pose.SLIDE;
        model.setupAnim(state);
        for(int i=0;i<4;i++)assertEquals(restX[i],torso.getChild(feet[i]).x);
    }

    private static void checkFoot(ModelPart torso,ModelPart.Cube body,String name) {
        var stack=new PoseStack();
        torso.translateAndRotate(stack);
        boolean[] joined={false};
        float[] low={Float.NEGATIVE_INFINITY};
        torso.getChild(name).visit(new PoseStack(),(pose,path,index,cube)->{
            for(var face:cube.polygons)for(var vertex:face.vertices()) {
                var p=pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),new Vector3f());
                low[0]=Math.max(low[0],16*stack.last().pose().transformPosition(p,new Vector3f()).y);
                p.mul(16);
                joined[0]|=p.x>body.minX&&p.x<body.maxX&&p.y>body.minY&&p.y<body.maxY&&p.z>body.minZ&&p.z<body.maxZ;
            }
        });
        assertTrue(joined[0],name+" has no corner inside the hatchling torso");
        assertEquals(24F,low[0],.001F,name+" left the bank");
    }
}
