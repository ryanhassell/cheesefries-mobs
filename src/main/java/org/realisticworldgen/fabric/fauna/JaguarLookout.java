package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A single patch of open shallows viewed from an existing branch. No fishing without a live target. */
record JaguarLookout(BlockPos water,Direction out) {
    static final int CHECK=36,WAIT=3*CHECK;

    static boolean inReach(Vec3 delta) {
        return delta.y<-.92&&delta.y>=-4.9&&delta.horizontalDistanceSqr()>=2.25
                &&delta.horizontalDistanceSqr()<24;
    }
    boolean open(Level level) {
        if(!level.isInWorldBounds(water.below(2))||!level.isInWorldBounds(water.above())
                ||!level.isLoaded(water)||!level.getWorldBorder().isWithinBounds(water))return false;
        var surface=level.getBlockState(water);
        if(!surface.is(Blocks.WATER)||!surface.getFluidState().isSource()
                ||!level.getBlockState(water.above()).isAir())return false;
        var bed=level.getBlockState(water.below());
        return bed.isSolid()||bed.is(Blocks.WATER)&&level.getBlockState(water.below(2)).isSolid();
    }
    Vec3 focus(int age) {
        // Sweep across the surface without looking through the banks.
        double offset=.44*Math.sin(age*Math.PI/CHECK);
        return Vec3.atBottomCenterOf(water).add(out.getStepZ()*offset,.94,-out.getStepX()*offset);
    }
}
