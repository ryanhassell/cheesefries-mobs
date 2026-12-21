package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** SF-11. Pause for a second mouthful at the edge of a pool. Only sample on the
 * existing peck roll and once before repeating. No block or item is consumed. */
final class MudskipperPeck {
    static final int DIP=14,REST=4,PAIR=DIP+REST+DIP;

    private static boolean exposedMud(LevelReader level,BlockPos pos,double feetY) {
        if(!level.hasChunkAt(pos))return false;
        var bed=level.getBlockState(pos);
        if(!Mudskipper.onMud(bed))return false;
        double top=pos.getY()+bed.getCollisionShape(level,pos).max(Direction.Axis.Y);
        return Math.abs(top-feetY)<.001&&level.getBlockState(pos.above()).isAir();
    }

    static int duration(LevelReader level,Vec3 feet,float yaw) {
        // Feet stand inside the mud cell (14/16), but above a full block of muddy roots.
        var bed=BlockPos.containing(feet.x,feet.y-.001,feet.z);
        if(!exposedMud(level,bed,feet.y))return 0;
        float angle=yaw*Mth.DEG_TO_RAD;
        var snout=BlockPos.containing(feet.x-.34*Mth.sin(angle),feet.y-.001,feet.z+.34*Mth.cos(angle));
        if(!snout.equals(bed)&&!exposedMud(level,snout,feet.y))return 0;
        for(var side:Direction.Plane.HORIZONTAL) {
            var edge=snout.relative(side);
            if(!level.hasChunkAt(edge))continue;
            var state=level.getBlockState(edge);
            if(state.is(Blocks.WATER)&&state.getFluidState().isSource()&&level.getBlockState(edge.above()).isAir())
                return PAIR;
        }
        return DIP;
    }

    static int advance(LevelReader level,Vec3 feet,float yaw,int left,boolean settled) {
        if(!settled||left<=0)return 0;
        if(left==DIP+1&&duration(level,feet,yaw)!=PAIR)return 0;
        return left-1;
    }
}
