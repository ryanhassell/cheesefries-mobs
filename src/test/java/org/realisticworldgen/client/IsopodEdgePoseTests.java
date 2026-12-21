package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IsopodEdgePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final ModelPart root=GiantIsopodModel.createBodyLayer().bakeRoot();
    private final GiantIsopodModel model=new GiantIsopodModel(root);
    private final GiantIsopodRenderState state=new GiantIsopodRenderState();

    private Vector3f tip(boolean right) {
        var stack=new PoseStack();
        var body=root.getChild("body");
        var part=body.getChild("head");
        body.translateAndRotate(stack);
        part.translateAndRotate(stack);
        for(int i=0;i<3;i++) {
            part=part.getChild((right?"antenna_right":"antenna_left")+i);
            part.translateAndRotate(stack);
        }
        return stack.last().pose().transformPosition(0,0,-2.5F/16,new Vector3f());
    }

    @Test void oneFeelerReachesForwardAndDipsWhileTheOtherKeepsSweeping() {
        for(boolean right:new boolean[]{true,false}) {
            float high=2,low=0;
            for(int i=0;i<256;i++) {
                state.ageInTicks=i;
                state.individual=(i/32)*.116F;
                state.probeRight=state.probeLeft=0;
                model.setupAnim(state);
                var other=tip(!right);
                var before=tip(right);
                if(right)state.probeRight=1;
                else state.probeLeft=1;
                model.setupAnim(state);
                assertEquals(other,tip(!right));
                var reach=tip(right);
                assertTrue(reach.z<before.z-.03F,()->"reach "+reach+" from "+before);
                assertTrue(reach.z<-.52F,()->"must reach the sampled lip "+reach);
                assertTrue(reach.x*(right?1:-1)>.20F);
                if(i%32==0) {high=2;low=0;}
                high=Math.min(high,reach.y);
                low=Math.max(low,reach.y);
                if(i%32==31)assertTrue(low-high>.035F,"tip should dip and lift");
            }
        }
    }

    @Test void antennaeStayOnTheirOwnSideAndInsideTheCheckedWater() {
        for(int i=0;i<256;i++) {
            state.ageInTicks=i*.96F;
            state.individual=i*.30173F%1;
            state.walkAnimationSpeed=(i%8)*.14F;
            state.walkAnimationPos=i*.379F;
            state.probeRight=state.probeLeft=(i%9)/8F;
            for(int mode=0;mode<3;mode++) {
                state.curled=mode==1?(i%32+1)/32F:0;
                state.gather=mode==2?(i%60+1)/60F:0;
                model.setupAnim(state);
                root.visit(new PoseStack(),(matrix,path,index,cube)->{
                    if(!path.contains("antenna"))return;
                    int side=path.contains("right")?1:-1;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        assertTrue(p.x*side>0,"antennae crossed");
                        assertTrue(p.y<1.5F,"feeler below the floor");
                        assertTrue(Math.hypot(p.x,p.z)<.70,"outside the sweep");
                    }
                });
            }
        }
    }

    @Test void curlAndFeedingOverrideBothProbesEvenOnTheFirstFrame() {
        for(int i=0;i<2;i++) {
            state.curled=i==0?.05F:0;
            state.gather=i==1?.02F:0;
            state.probeLeft=state.probeRight=0;
            model.setupAnim(state);
            var right=tip(true);
            var left=tip(false);
            state.probeLeft=state.probeRight=1;
            model.setupAnim(state);
            assertEquals(right,tip(true));
            assertEquals(left,tip(false));
        }
    }

    @Test void feedingDoesNotMultiplyTheBiteByTheAgeOfTheAnimal() {
        state.ageInTicks=96000;
        state.gather=.5F;
        model.setupAnim(state);
        var before=tip(true);
        state.ageInTicks+=2;
        state.gather+=1F/60;
        model.setupAnim(state);
        assertTrue(before.distance(tip(true))<.08F);
    }
}
