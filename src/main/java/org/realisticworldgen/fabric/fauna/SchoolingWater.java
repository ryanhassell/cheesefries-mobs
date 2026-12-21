package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** The final natural spawn check runs after biome selection and before a fish joins its school.
 * Planet placement already uses each species' stock row. */
final class SchoolingWater {
    private SchoolingWater() {}

    static boolean vanilla(ServerLevel level,EntitySpawnReason reason) {
        return reason==EntitySpawnReason.NATURAL&&level.dimension()==Level.OVERWORLD&&MobSpawns.planet(level)==null;
    }

    private static boolean open(LevelAccessor level,BlockPos pos) {
        var state=level.getBlockState(pos);
        return state.getFluidState().is(FluidTags.WATER)&&state.getCollisionShape(level,pos).isEmpty();
    }

    /** Count adjoining swimmable cells, stopping at the first obstruction or the limit. */
    private static int count(LevelAccessor level,BlockPos pos,Direction direction,int limit) {
        var cursor=pos.mutable();
        int found=0;
        while(found<limit&&open(level,cursor.move(direction)))found++;
        return found;
    }

    /** Deep ocean rows require continuous open water on each side of the selected cell. */
    static boolean band(ServerLevel level,BlockPos pos,int above,int below) {
        return level.hasChunkAt(pos)&&open(level,pos)
                &&count(level,pos,Direction.DOWN,below)==below&&count(level,pos,Direction.UP,above)==above;
    }

    /** An ice-edge pod can swim over a trench. Stop as soon as the minimum depth is proven. */
    static boolean atLeast(ServerLevel level,BlockPos pos,int minimum) {
        if(!open(level,pos))return false;
        int below=count(level,pos,Direction.DOWN,minimum-1);
        int needed=minimum-1-below;
        return needed==0||count(level,pos,Direction.UP,needed)==needed;
    }

    /** Freshwater rows use the depth of the entire column, including the occupied cell. */
    static boolean depth(ServerLevel level,BlockPos pos,int min,int max) {
        if(!open(level,pos))return false;
        int below=count(level,pos,Direction.DOWN,max);
        if(below>=max)return false;
        int depth=1+below+count(level,pos,Direction.UP,max-below);
        return depth>=min&&depth<=max;
    }

    /** Free herring keep their band below the surface even over a deep trench. */
    static boolean herring(ServerLevel level,BlockPos pos) {
        if(pos.getY()>level.getSeaLevel()||!open(level,pos))return false;
        int above=count(level,pos,Direction.UP,SmallFaunaStock.Rules.HERRING_BELOW_MOST+1);
        if(above<SmallFaunaStock.Rules.HERRING_BELOW_LEAST||above>SmallFaunaStock.Rules.HERRING_BELOW_MOST)return false;
        int needed=MobSpawns.HERRING_DEEPEST-1-above;
        return needed<=0||count(level,pos,Direction.DOWN,needed)==needed;
    }
}
