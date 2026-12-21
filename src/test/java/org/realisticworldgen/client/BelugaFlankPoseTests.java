package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Beluga;

import static org.junit.jupiter.api.Assertions.*;

class BelugaFlankPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private double reach(BelugaModel model,boolean calf,int tick,double side) {
        var state=new BelugaRenderState();
        BelugaRenderer.fill(state,Beluga.Work.SWIM,.65F,true,!calf,calf,calf?.75F:.21F);
        state.ageInTicks=tick;
        model.setupAnim(state);
        double[] width={0};
        var out=new Vector3f();
        model.root().visit(new PoseStack(),(pose,path,index,box)->{
            for(int i=0;i<8;i++) {
                float x=(i&1)==0?box.minX:box.maxX,y=(i&2)==0?box.minY:box.maxY,z=(i&4)==0?box.minZ:box.maxZ;
                width[0]=Math.max(width[0],side*pose.pose().transformPosition(x/16,y/16,z/16,out).x);
            }
        });
        return width[0];
    }

    @Test void theTwoSwimCyclesLeaveClearWaterBetweenTheClosestFins() {
        var adult=new BelugaModel(BelugaModel.createBodyLayer().bakeRoot());
        var calf=new BelugaModel(BelugaModel.createCalfLayer().bakeRoot());
        for(int side:new int[]{-1,1})for(int tick=0;tick<120;tick++) {
            double a=Beluga.BULL_SCALE*reach(adult,false,tick,side);
            double b=reach(calf,true,tick,-side);
            assertTrue(a>.55&&b>.16);
            assertTrue(a+b<1.3,"combined reach "+(a+b));
        }
    }
}
