package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.RotatedPillarBlock;
import org.realisticworldgen.fabric.PlanetChunkGenerator;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.Noise;

/** One independent draw for a whole fallen trunk, including runs crossing a chunk boundary. */
public final class HollowLogs {
    private HollowLogs() {}

    static boolean chosen(long seed,BlockPos first) {
        return Math.floorMod(Noise.mix(seed ^ first.asLong() ^ 0x5341424C4544454EL),6)==0;
    }

    public static void decorate(WorldGenLevel level,BlockPos first,Direction along,int length) {
        if(length<1||!along.getAxis().isHorizontal()||!chosen(level.getSeed(),first)) return;
        if(!(level.getLevel().getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator)) return;
        if(!MobSpawns.sableColumn(generator.model(),first.getX(),first.getZ())) return;
        var log=level.getBlockState(first);
        var hollow=HollowLogBlock.forLog(log.getBlock());
        if(hollow==null||log.getValue(RotatedPillarBlock.AXIS)!=along.getAxis()) return;
        // Custom trunk providers may mix states. Keep those runs intact.
        for(int i=1;i<length;i++) if(level.getBlockState(first.relative(along,i))!=log) return;
        var ring=hollow.defaultBlockState().setValue(RotatedPillarBlock.AXIS,along.getAxis());
        for(int i=0;i<length;i++) level.setBlockAndUpdate(first.relative(along,i),ring);
    }
}
