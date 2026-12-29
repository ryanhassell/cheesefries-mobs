package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ColonyRoostOrderTests {
    @Test void matchesEveryVanillaTieAtOrigin() { check(BlockPos.ZERO); }
    @Test void crossesNegativeChunkEdges() { check(new BlockPos(-16,-63,-1)); }
    @Test void crossesPositiveChunkEdges() { check(new BlockPos(15,319,32)); }
    @Test void reusesOffsetsWithoutRetainingThePreviousHome() {
        check(new BlockPos(512,3,-17));
        check(new BlockPos(-513,25,63));
    }

    private static void check(BlockPos home) {
        var cell=new BlockPos.MutableBlockPos();
        int index=0;
        for(var expected:BlockPos.withinManhattan(home,18)) {
            CaveColonyRenderer.restCell(cell,home,index++);
            assertEquals(expected,cell);
        }
        assertEquals(index,CaveColonyRenderer.restCells());
    }

    @Test void duskBatsClimbFromTheirStreamThenRejoinTheUsualSpiral() {
        var s=new CaveColonyRenderer.State();
        s.yaw=179;
        var stack=new PoseStack();
        for(int count:new int[]{40,113,120}) {
            s.count=count;
            for(int i=0;i<count;i++) {
                float phase=i*2.39996F+81;
                s.spiralStart=405;
                float previous=0,yaw=s.yaw;
                for(int frame=0;frame<=320;frame++) {
                    float t=s.ageInTicks=s.spiralStart+frame*.5F;
                    stack.pushPose();
                    float angle=CaveColonyRenderer.spiral(stack,s,i,phase);
                    var p=stack.last().pose();
                    if(frame==0) {
                        assertEquals(.62F*Mth.cos(phase+t*.018F),p.m30());
                        assertEquals(.48F*Mth.sin(phase+t*.085F),p.m31());
                        assertEquals(.62F*Mth.sin(phase+t*.018F),p.m32());
                        assertEquals(s.yaw,angle);
                    } else {
                        assertTrue(Math.abs(p.m31()-previous)<.25F);
                        assertTrue(Math.abs(Mth.wrapDegrees(angle-yaw))<23);
                        if(frame>40)assertTrue(p.m31()>=previous);
                    }
                    if(frame==320) {
                        float h=((i+.25F)/count+t*.0045F)%1F;
                        assertEquals(47*h,p.m31());
                        s.spiralStart=-1;
                        var late=new PoseStack();
                        assertEquals(angle,CaveColonyRenderer.spiral(late,s,i,phase));
                        assertEquals(p,late.last().pose());
                    }
                    previous=p.m31();
                    yaw=angle;
                    stack.popPose();
                }
            }
        }
    }
}
