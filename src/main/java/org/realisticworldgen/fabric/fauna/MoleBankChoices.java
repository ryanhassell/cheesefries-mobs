package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;

/** The global 7/1/1 registration spends its entire pack at the selected cell.
 * Other groups may still walk to a bank, so keep their original SpawnerData. */
record MoleBankChoices(WeightedList<SpawnerData> base,EntityType<?> type,WeightedList<SpawnerData> without) {
    // One immutable pair per worker. Never cache a level, a position, or a block test.
    private static final ThreadLocal<MoleBankChoices> LAST=new ThreadLocal<>();

    static WeightedList<SpawnerData> at(WeightedList<SpawnerData> base,ServerLevel level,BlockPos pos) {
        var lists=of(base,StarMoleContent.TYPE);
        if(lists.without==base)return base;
        var chunk=level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()));
        return lists.at(chunk,pos);
    }

    static MoleBankChoices of(WeightedList<SpawnerData> base,EntityType<?> type) {
        var last=LAST.get();
        if(last!=null&&last.base==base&&last.type==type)return last;
        var rows=base.unwrap();
        var without=base;
        for(int i=0;i<rows.size();i++) {
            var row=rows.get(i);
            if(row.value().type()!=type||row.weight()!=7)continue;
            var count=row.value().count();
            if(count.minInclusive()!=1||count.maxInclusive()!=1)continue;
            var kept=WeightedList.<SpawnerData>builder();
            for(int j=0;j<rows.size();j++)if(j!=i)kept.add(rows.get(j).value(),rows.get(j).weight());
            without=kept.build();
            break;
        }
        var result=new MoleBankChoices(base,type,without);
        LAST.set(result);
        return result;
    }

    WeightedList<SpawnerData> at(BlockGetter chunk,BlockPos pos) {
        // Unknown columns keep the original roll. Water, sky and climate stay in bank().
        if(chunk==null||base==without)return base;
        return chunk.getBlockState(pos).isAir()&&StarMole.soft(chunk.getBlockState(pos.below()))?base:without;
    }
}
