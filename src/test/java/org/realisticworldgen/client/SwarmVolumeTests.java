package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BrineShrimpShape;
import org.realisticworldgen.fabric.fauna.KrillShape;

import static org.junit.jupiter.api.Assertions.*;

class SwarmVolumeTests {
    @Test void driftAndFlickKeepTheOriginalOffsetsAndHeading() {
        float[] at=new float[3];
        for(int i:new int[]{7,47}) {
            var shape=i==7?BrineShrimpShape.VOLUME:KrillShape.VOLUME;
            float yaw=SwarmDraw.heading(847,i,260.625F);
            assertEquals(yaw,SwarmDraw.volumeAndHeading(shape,847,i,260.625F,0,at));
            assertArrayEquals(i==7?new float[]{.35662597F,.02185599F,.0018418051F}
                    :new float[]{-.34751248F,-.010216443F,.585722F},at,1e-6F);
            assertEquals(yaw,SwarmDraw.volumeAndHeading(shape,847,i,260.625F,.875F,at));
            assertArrayEquals(i==7?new float[]{.23905364F,.033589557F,.09626013F}
                    :new float[]{-.28213128F,-.010939587F,.93818134F},at,1e-6F);
        }
    }

    @Test void aDifferentSwarmAfterCullingUsesItsOwnHeadingImmediately() {
        var krill=KrillSwarmModel.createBodyLayer().bakeRoot();
        var shrimp=BrineShrimpSwarmModel.createBodyLayer().bakeRoot();
        var k=new KrillSwarmModel(krill);
        var b=new BrineShrimpSwarmModel(shrimp);
        var ks=new KrillSwarmRenderState();
        var bs=new BrineShrimpSwarmRenderState();
        ks.count=60;
        bs.count=16;
        for(int seed:new int[]{847,99,-42}) {
            ks.seed=bs.seed=seed;
            ks.ageInTicks=bs.ageInTicks=12.25F;
            ks.distanceToCameraSq=bs.distanceToCameraSq=seed==99?577:576;
            k.setupAnim(ks);
            b.setupAnim(bs);
            assertEquals(seed!=99,krill.getChild("m47").visible);
            assertEquals(seed!=99,shrimp.getChild("m15").visible);
            if(seed==99)continue;
            assertEquals(SwarmDraw.heading(seed,47,12.25F),krill.getChild("m47").yRot);
            assertEquals(SwarmDraw.heading(seed,15,12.25F),shrimp.getChild("m15").yRot);
        }
    }
}
