package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlounderDescentPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void noseLeadsAndBothBanksFitTheCheckedWater() {
        var state=new FlounderRenderState();
        var root=FlounderModel.createBodyLayer().bakeRoot();
        var model=new FlounderModel(root);
        state.inWater=true;
        state.dive=1;
        state.glide=.55F;
        float min=0,max=0;
        for(int i=0;i<240;i++) {
            state.ageInTicks=i;
            state.ripple=i*.615F;
            state.individual=i*.237F%1;
            var pose=FlounderModel.pose(state);
            assertTrue(pose.pitch()>.12F);
            min=Math.min(min,pose.roll());
            max=Math.max(max,pose.roll());
            model.setupAnim(state);
            float scale=FlounderRenderer.scaleOf(state.individual);
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    assertTrue(scale*Math.hypot(p.x,p.z)<.66,"tail outside clearance");
                    float height=(1.5F-p.y)*scale;
                    assertTrue(height>-.04F&&height<.4F,()->path+" height "+height);
                }
            });
        }
        assertTrue(min<-.10F&&max>.10F);
    }

    @Test void strikeFleeBurialAndFlopOverrideTheDive() {
        for(int i=0;i<4;i++) {
            var state=new FlounderRenderState();
            state.glide=.55F;
            state.strike=i==0?.3F:0;
            state.flee=i==1?.1F:0;
            state.settled=i==2?.1F:0;
            state.inWater=i!=3;
            var original=FlounderModel.pose(state);
            state.dive=1;
            var interrupted=FlounderModel.pose(state);
            assertEquals(original.pitch(),interrupted.pitch());
            assertEquals(original.roll(),interrupted.roll());
        }
    }
}
