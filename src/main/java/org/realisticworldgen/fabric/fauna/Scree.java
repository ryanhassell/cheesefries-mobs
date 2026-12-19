package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** Crags use the same local treeline and relief limits as ibex. */
final class Scree {
    private Scree() {}
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&MobSpawns.cragColumn(planet,pos.getX(),pos.getZ())&&step(level,pos);
    }
    static boolean step(LevelAccessor level,BlockPos pos) {
        if(!level.hasChunkAt(pos))return false;
        var floor=pos.below();
        return level.getBlockState(floor).isFaceSturdy(level,floor,Direction.UP)
                &&clear(level,pos)&&clear(level,pos.above());
    }
    static boolean clear(LevelAccessor level,BlockPos pos) {
        return level.getFluidState(pos).isEmpty()&&level.getBlockState(pos).getCollisionShape(level,pos).isEmpty();
    }
}
