package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.AbstractList;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BelugaClearanceTests {
    @Test void repeatedPodMembersReuseBakedBoxPaths() {
        var chest=BelugaModel.createBodyLayer().bakeRoot().getChild("chest");
        var box=new ModelPart.Cube[1];
        chest.visit(new PoseStack(),(pose,path,i,cube)->{if(path.isEmpty())box[0]=cube;});
        assertNotNull(box[0]);
        // Add one instrumented box to the otherwise empty root.
        var counted=new AbstractList<ModelPart.Cube>() {
            int reads;
            @Override public int size() {return 1;}
            @Override public ModelPart.Cube get(int i) {reads++;return box[0];}
        };
        var model=new BelugaModel(new ModelPart(counted,Map.of("chest",chest)));
        var state=new BelugaRenderState();
        state.pose=BelugaRenderState.Pose.SWIM;
        model.setupAnim(state);
        int first=counted.reads;
        assertTrue(first>0);
        for(int i=1;i<=60;i++) {
            state.ageInTicks=i;
            state.yRot=i-30;
            model.setupAnim(state);
        }
        assertEquals(first,counted.reads);
    }

    @Test void transformedExtremumMatchesEveryCornerWhileRollingAndSwimming() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?BelugaModel.createCalfLayer():BelugaModel.createBodyLayer()).bakeRoot();
            var chest=root.getChild("chest");
            float rest=chest.y;
            var model=new BelugaModel(root);
            var state=new BelugaRenderState();
            state.calf=state.isBaby=calf;
            state.weight=null;
            boolean lifted=false;
            // These poses have no chest height channel, so resetting Y undoes only the clearance correction.
            for(var pose:new BelugaRenderState.Pose[]{BelugaRenderState.Pose.SWIM,BelugaRenderState.Pose.FLEE,BelugaRenderState.Pose.RUB}) {
                state.pose=pose;
                for(int i=0;i<=100;i++) {
                    state.progress=i/100F;
                    state.ageInTicks=i;
                    state.yRot=i-50;
                    state.xRot=35-i*.7F;
                    model.setupAnim(state);
                    float actual=chest.y;
                    chest.y=rest;
                    float[] low={Float.NEGATIVE_INFINITY};
                    var point=new Vector3f();
                    root.visit(new PoseStack(),(part,path,index,cube)->{
                        for(int k=0;k<8;k++) {
                            float x=(k&1)==0?cube.minX:cube.maxX;
                            float y=(k&2)==0?cube.minY:cube.maxY;
                            float z=(k&4)==0?cube.minZ:cube.maxZ;
                            low[0]=Math.max(low[0],part.pose().transformPosition(x/16F,y/16F,z/16F,point).y*16F);
                        }
                    });
                    float lift=Math.max(0F,low[0]-BelugaModel.FLOOR-BelugaModel.SINK_OK);
                    assertEquals(rest-lift,actual);
                    lifted|=lift>0;
                }
            }
            assertTrue(lifted);
        }
    }
}
