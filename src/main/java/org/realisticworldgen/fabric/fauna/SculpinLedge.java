package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** SF-13. A shallow pocket with a stone ceiling and back, one ordinary hop in from open water. */
record SculpinLedge(BlockPos seat,Direction out) {
    static boolean calm(boolean day,int hurt,float fear) {
        return day&&hurt==0&&fear<.8F;
    }

    /** Only at the end of a hold. Both cells have full water over a level bed, so the entire
     *  swept body and hop arc fit, including the approach from an off-centre starting point. */
    static SculpinLedge find(LevelReader level,Vec3 feet,double bed) {
        var mouth=BlockPos.containing(feet.x,bed+.1,feet.z);
        if(bed!=mouth.getY()||feet.y<bed||feet.y>bed+.12
                ||Math.abs(feet.x-mouth.getX()-.5)>.26||Math.abs(feet.z-mouth.getZ()-.5)>.26
                ||!open(level,mouth)) return null;
        for(var inward:Direction.Plane.HORIZONTAL) {
            var seat=mouth.relative(inward);
            if(covered(level,seat,inward)) return new SculpinLedge(seat,inward.getOpposite());
        }
        return null;
    }

    private static boolean pool(LevelReader level,BlockPos cell) {
        var water=level.getBlockState(cell);
        var bed=cell.below();
        return water.is(Blocks.WATER)&&water.getFluidState().isSource()
                &&level.getBlockState(bed).isCollisionShapeFullBlock(level,bed);
    }

    private static boolean open(LevelReader level,BlockPos cell) {
        if(!level.hasChunkAt(cell)||!pool(level,cell)) return false;
        var above=level.getBlockState(cell.above());
        return above.isAir()||above.is(Blocks.WATER);
    }

    private static boolean covered(LevelReader level,BlockPos seat,Direction inward) {
        var back=seat.relative(inward);
        return level.hasChunkAt(seat)&&SculpinRules.stone(level.getBlockState(seat.above()))
                &&pool(level,seat)&&level.hasChunkAt(back)&&SculpinRules.isRock(level.getBlockState(back));
    }

    boolean intact(LevelReader level) {
        return open(level,seat.relative(out))&&covered(level,seat,out.getOpposite());
    }

    /** Keep the original hop only while the fish remains in its checked two-cell corridor. */
    boolean onCourse(Vec3 feet,int hopTick) {
        double left=hopTick==0?0:1-(hopTick-1)/(double)SculpinRules.HOP_TICKS;
        double dx=feet.x-seat.getX()-.5-left*out.getStepX();
        double dz=feet.z-seat.getZ()-.5-left*out.getStepZ();
        return Math.abs(dx)<=.275&&Math.abs(dz)<=.275&&feet.y>=seat.getY()&&feet.y<seat.getY()+.4;
    }

    float faceOpening(float yaw) {
        return Mth.approachDegrees(yaw,out.toYRot(),8F);
    }
}
