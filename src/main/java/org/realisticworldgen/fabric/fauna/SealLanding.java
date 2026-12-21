package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

/** BF-B4. One synchronous search of the waterline. Do not retain the loaded columns between ticks. */
final class SealLanding {
    private final LevelReader level;
    private final Spots.LoadedColumns chunks;

    SealLanding(LevelReader level,BlockPos origin) {
        this.level=level;
        chunks=new Spots.LoadedColumns(level,origin.getX(),origin.getZ());
    }

    boolean available(BlockPos feet) {
        if(!chunks.loaded(feet.getX(),feet.getZ())||!level.getBlockState(feet).isAir())return false;
        var pad=feet.below();
        var floor=level.getBlockState(pad);
        if(!(floor.isSolidRender()||floor.is(Blocks.ICE)||floor.is(Blocks.FROSTED_ICE)
                ||floor.is(Blocks.PACKED_ICE)||floor.is(Blocks.BLUE_ICE)))return false;
        if(floor.is(Blocks.MAGMA_BLOCK)||!floor.getFluidState().isEmpty()
                ||!floor.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE,pad))return false;
        for(var side:Direction.Plane.HORIZONTAL) {
            var edge=feet.relative(side);
            if(!chunks.loaded(edge.getX(),edge.getZ()))continue;
            // An ordinary floe replaces the uppermost water cell. A low bank can be a step lower.
            var state=level.getBlockState(edge);
            if(state.isAir()) {
                edge=edge.below();
                state=level.getBlockState(edge);
            } else if(!level.getBlockState(edge.above()).isAir())continue;
            if(state.getFluidState().is(Fluids.WATER)&&!state.is(Blocks.BUBBLE_COLUMN)
                    &&state.getCollisionShape(EmptyBlockGetter.INSTANCE,edge).isEmpty())return true;
        }
        return false;
    }

    boolean renew(BlockPos spot,Spots.Claims claims,java.util.UUID seal,long now) {
        return available(spot)&&claims.refresh(spot,SealHaulOutGoal.CLAIM,seal,now);
    }

    /** Keep even the bull's intended footprint inside the selected block. */
    static Vec3 point(BlockPos spot,double width,RandomSource random) {
        double jitter=Math.clamp((1-width)*.5,0,LooseSpots.POINT_R);
        return LooseSpots.point(spot,spot.getY(),random,jitter);
    }

    /** Path arrival permits a whole block of height error. The rest pose needs a dry landing. */
    static boolean settled(BlockPos spot,Vec3 feet,boolean onGround,boolean wet) {
        return onGround&&!wet&&Math.abs(feet.y-spot.getY())<.05
                &&Math.abs(feet.x-spot.getX()-.5)<.5&&Math.abs(feet.z-spot.getZ()-.5)<.5;
    }
}
