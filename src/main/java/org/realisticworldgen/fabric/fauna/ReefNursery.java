package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;

/** MF-B13. A reef pup patrols open nursery flats. Count water cells as at birth,
 * then use the actual water height for the existing dorsal-fin pose. */
final class ReefNursery {
    private ReefNursery() {}

    static Vec3 point(LevelReader level,PatrolWaterGoal.Patrol p,BlockPos cell,double height) {
        if(!level.hasChunkAt(cell))return null;
        var top=cell.above(ReefShark.NURSERY);
        for(int i=0;i<=2*ReefShark.NURSERY;i++,top=top.below()) {
            var state=level.getBlockState(top);
            if(state.isAir())continue;
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()||!level.getBlockState(top.above()).isAir())return null;
            var bed=top.below();
            for(int depth=1;depth<=ReefShark.NURSERY;depth++,bed=bed.below()) {
                var floor=level.getBlockState(bed);
                if(floor.is(Blocks.WATER)&&floor.getFluidState().isSource())continue;
                if(depth<p.minDepth()||!floor.getFluidState().isEmpty()
                        ||floor.is(Blocks.MAGMA_BLOCK)||!floor.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE,bed))return null;
                var column=new PatrolWaterGoal.Column(bed.getY(),top.getY(),top.getY()+state.getFluidState().getHeight(level,top));
                double y=PatrolWaterGoal.heightIn(p,column,height,.5);
                // A pup's whole box stays inside the checked cell, even on the last block before a drop-off.
                return new Vec3(top.getX()+.5,y,top.getZ()+.5);
            }
            return null;
        }
        return null;
    }
}
