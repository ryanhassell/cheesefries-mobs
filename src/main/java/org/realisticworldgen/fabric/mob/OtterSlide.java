package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A short belly slide along a natural terrace. Positions are supporting blocks, including the
 * surface water itself. The bit at each step records whether the ground drops there. */
record OtterSlide(BlockPos top, Direction way, int length, int drops) {
    static final int MIN_RUN=3, MAX_RUN=SlideGoal.RUN_MOST;
    private static final int COAST=3;

    static OtterSlide find(LevelReader level,BlockPos top) {
        if(!level.hasChunkAt(top)||!soil(level.getBlockState(top))||!room(level,top)) return null;
        for(Direction way:Direction.Plane.HORIZONTAL) {
            var run=trace(level,top,way);
            if(run!=null)return run;
        }
        return null;
    }

    private static OtterSlide trace(LevelReader level,BlockPos top,Direction way) {
        int mask=0;
        BlockPos floor=top;
        boolean soft=level.getBlockState(top).is(Blocks.MUD);
        for(int i=1;i<=MAX_RUN;i++) {
            floor=floor.relative(way);
            if(!level.hasChunkAt(floor))return null;
            BlockState state=level.getBlockState(floor);
            if(clear(state)) {
                // Step onto support, never leave the cursor hovering one above it.
                if(!level.getBlockState(floor.above(2)).isAir())return null;
                floor=floor.below();
                mask|=1<<i;
                state=level.getBlockState(floor);
            }
            if(top.getY()-floor.getY()>SlideGoal.DROP_MOST)return null;
            if(state.is(Blocks.WATER)) {
                if(i<MIN_RUN||top.getY()-floor.getY()<SlideGoal.DROP_LEAST||!pool(level,floor,way,top.getY()))return null;
                return new OtterSlide(top,way,i,mask);
            }
            if(!soil(state)||!room(level,floor))return null;
            // Mud sits an eighth low. A full block on the same course would catch the chest.
            if(soft&&(mask&(1<<i))==0&&!state.is(Blocks.MUD))return null;
            soft=state.is(Blocks.MUD);
            for(int y=floor.getY()+3;y<=top.getY()+1;y++)
                if(!level.getBlockState(floor.atY(y)).isAir())return null;
        }
        return null;
    }

    private static boolean clear(BlockState state) {
        return state.isAir()||OtterBank.turf(state);
    }

    private static boolean room(LevelReader level,BlockPos floor) {
        return clear(level.getBlockState(floor.above()))&&clear(level.getBlockState(floor.above(2)));
    }

    private static boolean soil(BlockState s) {
        return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.COARSE_DIRT)
                ||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.MUD)||s.is(Blocks.CLAY)
                ||s.is(Blocks.SAND)||s.is(Blocks.GRAVEL)||s.is(Blocks.PODZOL)||s.is(Blocks.SNOW_BLOCK);
    }

    private static boolean pool(LevelReader level,BlockPos entry,Direction way,int crest) {
        // Room to fall past the lip, then coast. A waterlogged obstacle is not open water.
        for(int i=0;i<=COAST;i++) {
            var p=entry.relative(way,i);
            if(!level.hasChunkAt(p))return false;
            var s=level.getBlockState(p);
            if(!s.is(Blocks.WATER)||!s.getFluidState().isSource()||!level.getBlockState(p.below()).is(Blocks.WATER)
                    ||!level.getBlockState(p.above()).isAir()||!level.getBlockState(p.above(2)).isAir())return false;
            for(int y=p.getY()+3;y<=crest+1;y++)
                if(!level.getBlockState(p.atY(y)).isAir())return false;
        }
        return true;
    }

    boolean intact(LevelReader level) {
        return level.hasChunkAt(top)&&soil(level.getBlockState(top))&&room(level,top)
                &&equals(trace(level,top,way));
    }

    boolean aligned(Vec3 feet) {
        return Math.abs(feet.x-top.getX()-.5)<=.08&&Math.abs(feet.z-top.getZ()-.5)<=.08
                &&Math.abs(feet.y-top.getY()-1)<=.14;
    }

    /** Stop supplying thrust at the water, after a sideways shove or if we missed the pool.
     * Leave falling and block collision to normal travel. */
    Vec3 glide(Vec3 feet,Vec3 velocity,double width) {
        double x=feet.x-top.getX()-.5,z=feet.z-top.getZ()-.5;
        double along=x*way.getStepX()+z*way.getStepZ();
        double side=z*way.getStepX()-x*way.getStepZ();
        if(Math.abs(side)+width*.5>.5||along<-.09||along>length+COAST-1
                ||velocity.horizontalDistanceSqr()>.5*.5||velocity.y>.18)return null;
        return new Vec3(way.getStepX()*SlideGoal.SHOVE,Math.min(velocity.y,-.03),
                        way.getStepZ()*SlideGoal.SHOVE);
    }
}
