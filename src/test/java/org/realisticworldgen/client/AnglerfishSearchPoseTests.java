package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Anglerfish;
import static org.junit.jupiter.api.Assertions.*;

class AnglerfishSearchPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final AnglerfishRenderState state=new AnglerfishRenderState();
    private float[] channels(float age,float weight,float lag) {
        state.inWater=true;
        state.searchAge=age;
        state.searchWeight=weight;
        state.ageInTicks=100+age;
        float[] result=new float[AnglerfishModel.N];
        AnglerfishModel.blended(state,lag,result);
        return result;
    }

    @Test void sweepMovesTheLitRodButNeverOpensTheJawOrStartsAStrike() {
        for(float own:new float[]{.25F,.75F}) {
            state.individual=own;
            for(int t=0;t<=32;t++) {
                float[] plain=channels(t,0,0),moving=channels(t,1,0);
                for(int i=0;i<plain.length;i++)
                    if(i!=AnglerfishModel.ROD_Z&&i!=AnglerfishModel.ROD_X)assertEquals(plain[i],moving[i]);
                if(t==0||t>=24)assertArrayEquals(plain,moving);
                if(t==6||t==18) {
                    float delta=moving[AnglerfishModel.ROD_Z]-plain[AnglerfishModel.ROD_Z];
                    assertEquals((t==6?1:-1)*(own<.5?23:-23),delta,.01);
                }
            }
        }
        assertEquals(Anglerfish.Glow.LIT,state.pose.glow());
    }

    @Test void interruptedSweepBlendsOutAndCannotOverrideAnyOtherPose() {
        for(var next:Anglerfish.Pose.values()) {
            if(next==Anglerfish.Pose.HOVER)continue;
            state.pose=next;
            state.prior=Anglerfish.Pose.HOVER;
            for(float portion:new float[]{0,.25F,.5F,.75F,1}) {
                state.blend=portion;
                var a=channels(6,0,0);
                var b=channels(6,1-portion,0);
                assertEquals(23F*(1-portion)*(1-portion),b[AnglerfishModel.ROD_Z]-a[AnglerfishModel.ROD_Z],.01);
                assertEquals(a[AnglerfishModel.JAW],b[AnglerfishModel.JAW]);
            }
        }
    }

    @Test void pendulumSettlesWithinTheCheckedWaterOnBothSides() {
        var root=AnglerfishModel.createBodyLayer().bakeRoot();
        var model=new AnglerfishModel(root);
        var bulb=root.getChild("root").getChild("body").getChild("rod").getChild("bulb");
        for(float own:new float[]{.15F,.9F})for(int step=0;step<=64;step++) {
            float t=step*.5F;
            state.individual=own;
            var delayed=channels(t,1,7.5F);
            var current=channels(t,1,0);
            model.setupAnim(state);
            assertEquals(Math.toRadians(delayed[AnglerfishModel.ROD_Z]-delayed[AnglerfishModel.ROD_Z0]
                    -current[AnglerfishModel.ROD_Z]),bulb.zRot,.001);
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    assertTrue(Math.hypot(p.x,p.z)<.5,path);
                    assertTrue(p.y<=1.53&&p.y>.90,()->path+" "+p.y);
                }
            });
        }
    }
}
