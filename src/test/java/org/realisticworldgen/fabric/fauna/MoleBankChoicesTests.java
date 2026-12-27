package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MoleBankChoicesTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    // The unit JVM only registers vanilla entities. Stand in for the singleton with a registered ambient type.
    private static SpawnerData one() {return new SpawnerData(EntityTypes.BAT,ConstantInt.of(1));}
    private static MoleBankChoices single() {
        return MoleBankChoices.of(WeightedList.<SpawnerData>builder().add(one(),7).build(),EntityTypes.BAT);
    }
    private static BlockGetter site(BlockPos feet,Block air,Block soil,int[] count) {
        return (BlockGetter)Proxy.newProxyInstance(BlockGetter.class.getClassLoader(),new Class<?>[]{BlockGetter.class},
                (proxy,method,args)->{
                    assertEquals("getBlockState",method.getName());
                    assertTrue(count[0]<2);
                    boolean first=count[0]++==0;
                    assertEquals(first?feet:feet.below(),args[0]);
                    return (first?air:soil).defaultBlockState();
                });
    }

    @Test void onlyRemoveTheSingleLegacyChoiceAndKeepAllOtherWeightsOrderAndPackIdentities() {
        var group=new SpawnerData(EntityTypes.BAT,UniformInt.of(1,2));
        var pair=new SpawnerData(EntityTypes.BAT,ConstantInt.of(2));
        var other=new SpawnerData(EntityTypes.COW,ConstantInt.of(1));
        var base=WeightedList.<SpawnerData>builder().add(other,7).add(one(),7).add(group,7).add(pair,7).add(one(),2).build();
        var lists=MoleBankChoices.of(base,EntityTypes.BAT);
        var pos=new BlockPos(-4003,34,-3519);
        int[] reads={0};
        var selected=lists.at(site(pos,Blocks.AIR,Blocks.STONE,reads),pos);
        assertEquals(2,reads[0]);
        assertEquals(5,base.unwrap().size());
        assertEquals(4,selected.unwrap().size());
        int i=0;
        for(int j:new int[]{0,2,3,4}) {
            var kept=selected.unwrap().get(i++);
            assertSame(base.unwrap().get(j).value(),kept.value());
            assertEquals(base.unwrap().get(j).weight(),kept.weight());
        }
    }

    @Test void noExtraReadsOrLoadsForUnknownSitesOrMissingEntry() {
        var rows=single();
        assertSame(rows.base(),rows.at(null,BlockPos.ZERO));
        var next=MoleBankChoices.of(rows.base(),EntityTypes.COW);
        int[] reads={0};
        assertSame(rows.base(),next.at(site(BlockPos.ZERO,Blocks.AIR,Blocks.STONE,reads),BlockPos.ZERO));
        assertEquals(0,reads[0]);
    }

    @Test void allSixNativeSoilsKeepTheWholeListAtAnyHeightIncludingChunkSeams() {
        var rows=single();
        for(var soil:List.of(Blocks.MUD,Blocks.DIRT,Blocks.CLAY,Blocks.GRASS_BLOCK,Blocks.ROOTED_DIRT,Blocks.MUDDY_MANGROVE_ROOTS))
            for(int y:new int[]{-12,33,64,141}) {
                var pos=new BlockPos(-16,y,15);
                int[] reads={0};
                assertSame(rows.base(),rows.at(site(pos,Blocks.AIR,soil,reads),pos));
                assertEquals(2,reads[0]);
            }
    }

    @Test void blockedFeetNeedOneReadAndNeverInspectWaterOrClimate() {
        var rows=single();
        for(var block:List.of(Blocks.STONE,Blocks.WATER,Blocks.SNOW)) {
            int[] reads={0};
            assertTrue(rows.at(site(BlockPos.ZERO,block,Blocks.CLAY,reads),BlockPos.ZERO).isEmpty());
            assertEquals(1,reads[0]);
        }
    }

    @Test void recheckObservesNewSoilAndDataReloadDoesNotReusePreviousChoices() {
        var rows=single();
        assertSame(rows,MoleBankChoices.of(rows.base(),EntityTypes.BAT));
        var pos=new BlockPos.MutableBlockPos(-16,33,15);
        assertTrue(rows.at(site(pos,Blocks.AIR,Blocks.SAND,new int[]{0}),pos).isEmpty());
        assertSame(rows.base(),rows.at(site(pos,Blocks.AIR,Blocks.DIRT,new int[]{0}),pos));
        pos.set(149,64,-2339);
        assertSame(rows.base(),rows.at(site(pos,Blocks.AIR,Blocks.MUDDY_MANGROVE_ROOTS,new int[]{0}),pos));
        var reloaded=single();
        assertNotSame(rows,reloaded);
        assertSame(reloaded.base(),reloaded.at(site(pos,Blocks.AIR,Blocks.CLAY,new int[]{0}),pos));
    }
}
