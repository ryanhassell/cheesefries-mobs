package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/** Return a flounder above a shelf drop to a soft bed. The regular
 * four-block bed check takes over the final approach and burial. */
final class FlounderDescent {
    private BlockPos bed;

    void cancel() {bed=null;}

    Vec3 step(LevelReader sea,Vec3 feet,Vec3 motion,int phase,boolean free) {
        if(!free||motion.y>.015||motion.y<-.09||motion.horizontalDistanceSqr()>.08*.08) {
            cancel();
            return null;
        }
        // No deep scan at rest on the floor. Off the shelf, check just
        // the current column once per second, staggered across fish.
        if(phase%20==0)bed=find(sea,BlockPos.containing(feet));
        if(bed==null)return null;
        if(bed.getX()!=Math.floor(feet.x)||bed.getZ()!=Math.floor(feet.z)
                ||Math.floor(feet.y)-bed.getY()<=4||!clear(sea,feet,motion)) {
            cancel();
            return null;
        }
        double sink=Math.max(-.055,Math.min(0,motion.y)-.009);
        return new Vec3(motion.x*.65,sink,motion.z*.65);
    }

    private static BlockPos find(LevelReader sea,BlockPos at) {
        if(!sea.hasChunkAt(at))return null;
        var cursor=at.mutable();
        for(int depth=1;depth<=30;depth++) {
            cursor.move(Direction.DOWN);
            if(cursor.getY()<sea.getMinY())break;
            var state=sea.getBlockState(cursor);
            if(!water(state,cursor))return depth>4&&Flounder.softBed(state)?cursor.immutable():null;
        }
        return null;
    }

    private static boolean clear(LevelReader sea,Vec3 feet,Vec3 motion) {
        // Check the next stroke, including the tail and residual drift.
        var low=BlockPos.containing(feet.x-.66+Math.min(0,motion.x),feet.y-.1,feet.z-.66+Math.min(0,motion.z));
        var high=BlockPos.containing(feet.x+.66+Math.max(0,motion.x),feet.y+.4,feet.z+.66+Math.max(0,motion.z));
        if(!sea.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high))if(!water(sea.getBlockState(p),p))return false;
        return true;
    }

    private static boolean water(BlockState state,BlockPos pos) {
        return !state.is(Blocks.BUBBLE_COLUMN)&&state.getFluidState().is(Fluids.WATER)
                &&state.getCollisionShape(EmptyBlockGetter.INSTANCE,pos).isEmpty();
    }
}
