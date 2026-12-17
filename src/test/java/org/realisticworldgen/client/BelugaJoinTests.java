package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BelugaJoinTests {
    @Test void speakingKeepsTheForeheadOnTheUpperLipAsTheJawOpens() {
        var root=BelugaModel.createBodyLayer().bakeRoot();
        var model=new BelugaModel(root);
        var skull=root.getChild("chest").getChild("neck").getChild("skull");
        var state=new BelugaRenderState();
        for(var pose:new BelugaRenderState.Pose[]{BelugaRenderState.Pose.SING,BelugaRenderState.Pose.FEED}) {
            state.pose=pose;
            float open=0;
            for(int i=0;i<=100;i++) {
                state.progress=i/100F;
                model.setupAnim(state);
                open=Math.max(open,skull.getChild("jaw").xRot);
                var forehead=new Vector3f();
                var lip=new Vector3f();
                skull.getChild("melon").visit(new PoseStack(),(part,path,index,cube)->
                        part.pose().transformPosition(0,cube.maxY/16,cube.minZ/16,forehead));
                skull.getChild("beak").visit(new PoseStack(),(part,path,index,cube)->
                        part.pose().transformPosition(0,cube.minY/16,cube.minZ/16,lip));
                assertTrue(forehead.y>lip.y && forehead.z>lip.z,pose+" frame "+i);
            }
            assertTrue(open>.14F);
        }
    }
}
