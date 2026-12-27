package org.realisticworldgen.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.ReindeerModel;
import org.realisticworldgen.client.ReindeerRenderState;
import org.realisticworldgen.client.ReindeerRenderer;

import static org.junit.jupiter.api.Assertions.*;

class ReindeerSnowPawTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlyAnOrdinaryDustingIsEligible() {
        for(int depth=1;depth<=8;depth++)
            assertEquals(depth==1,ReindeerSnowPaw.thin(Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,depth)));
        for(var block:new net.minecraft.world.level.block.Block[]{
                Blocks.SNOW_BLOCK,Blocks.POWDER_SNOW,Blocks.GRASS_BLOCK,Blocks.AIR,Blocks.WATER})
            assertFalse(ReindeerSnowPaw.thin(block.defaultBlockState()));
    }

    @Test void originalCraterAndIdleNeverKickExtraSnow() {
        for(int progress=0;progress<=100;progress++) {
            assertEquals(progress/100F,ReindeerSnowPaw.strength(progress));
            for(int t=1;t<=32;t++)assertFalse(ReindeerSnowPaw.strike(progress,t));
        }
    }

    @Test void everyStartGivesOneOrTwoGroundedScrapesWithSmoothEntryAndExit() {
        for(int t=0;t<1024;t++) {
            int hits=0;
            float last=0;
            for(int i=1;i<=ReindeerSnowPaw.DURATION;i++) {
                float dig=ReindeerSnowPaw.strength(-i);
                assertTrue(dig>=0&&dig<=1&&Math.abs(dig-last)<.2F);
                if(ReindeerSnowPaw.strike(-i,t+i)) {
                    hits++;
                    assertEquals(1F,dig);
                }
                last=dig;
            }
            assertEquals(0F,last);
            assertTrue(hits==1||hits==2);
        }
    }

    @Test void cueTracksThePlantedForehoofOfBothBakedRigs() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?ReindeerModel.createCalfLayer():ReindeerModel.createBodyLayer()).bakeRoot();
            var model=new ReindeerModel(root,calf);
            var state=new ReindeerRenderState();
            state.isBaby=calf;
            state.antlered=!calf;
            state.dig=1;
            float scale=calf?ReindeerRenderer.CALF:1F;
            Vec3 toe=ReindeerSnowPaw.hoof(Vec3.ZERO,0,calf);
            double maxGap=0,maxHeight=0;
            for(int t=1;t<1024;t++)if(ReindeerSnowPaw.strike(-15,t)) {
                state.ageInTicks=t;
                state.individual=t%13/13F;
                model.setupAnim(state);
                var pose=new PoseStack();
                var part=root;
                // Studio bakes leg1 on positive X, the side of the powder cue.
                for(String name:new String[]{"body","leg1"}) {
                    part=part.getChild(name);
                    part.translateAndRotate(pose);
                }
                var sole=pose.last().pose().transformPosition(new Vector3f(0,12F/16,0));
                maxGap=Math.max(maxGap,Math.hypot(sole.x*scale-toe.x,-sole.z*scale-toe.z));
                maxHeight=Math.max(maxHeight,Math.abs((1.5-sole.y)*scale));
            }
            assertTrue(maxGap<.10);
            assertTrue(maxHeight<.07);
            var rotated=ReindeerSnowPaw.hoof(new Vec3(-16,64,15),90,calf);
            assertEquals(-16-toe.z,rotated.x,1e-6);
            assertEquals(15+toe.x,rotated.z,1e-6);
        }
    }
}
