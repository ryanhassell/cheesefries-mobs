package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Spot;
import org.realisticworldgen.fabric.fauna.VanillaWildlife.WaterSite;

import static org.junit.jupiter.api.Assertions.*;

class SpawnSiteTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aDryColumnNeedsOneReadAndNeverProbesTheBed() {
        var pos=new BlockPos(-16,64,15);
        int[] reads={0};
        var dry=(BlockGetter)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{BlockGetter.class},
                (proxy,method,args)->{
                    assertEquals("getFluidState",method.getName());
                    assertEquals(pos,args[0]);
                    reads[0]++;
                    return Fluids.EMPTY.defaultFluidState();
                });
        var site=WaterSite.at(dry,pos);
        for(var spot:Spot.values())assertFalse(site.allows(spot));
        assertEquals(1,reads[0]);
    }

    @Test void anOpenWaterRowStillWorksOnTheBottomButCrawlersNeedTheBed() {
        assertTrue(WaterSite.OPEN.allows(Spot.WATER));
        assertTrue(WaterSite.BED.allows(Spot.WATER));
        for(var spot:new Spot[]{Spot.BED,Spot.BURROW}) {
            assertFalse(WaterSite.OPEN.allows(spot));
            assertTrue(WaterSite.BED.allows(spot));
        }
        for(var site:WaterSite.values())assertFalse(site.allows(Spot.LAND));
    }
}
