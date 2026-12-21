package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** SF-19. Two small tugs on the grass already at the beak.
 * No search, plant edits or additional food rewards. */
final class TurtleMeadow {
    static final int DURATION=40;
    private TurtleMeadow() {}

    static int phase(int tick) {
        if(tick>=6&&tick<14)return 1;
        if(tick>=23&&tick<31)return 2;
        return 0;
    }

    static float ease(float previous,PaintedTurtle.Work work,int phase) {
        float target=work!=PaintedTurtle.Work.FORAGE?0:phase==1?1:phase==2?-1:0;
        return previous+Math.clamp(target-previous,-.2F,.2F);
    }

    private static boolean plant(BlockState state) {
        return state.is(Blocks.SEAGRASS)||state.is(Blocks.TALL_SEAGRASS)
                &&state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER;
    }

    /** The swimming rig puts the mouth .66 to .71 blocks ahead. Keep both
     * sides of the tug inside this tuft and recheck contact after drift. */
    static BlockPos contact(LevelReader water,Vec3 feet,float yaw,Vec3 drift) {
        if(drift.lengthSqr()>.045*.045)return null;
        var lip=feet.add(Vec3.directionFromRotation(0,yaw).scale(.68));
        var tuft=BlockPos.containing(lip);
        if(feet.y-tuft.getY()>.5||Math.abs(lip.x-tuft.getX()-.5)>.34
                ||Math.abs(lip.z-tuft.getZ()-.5)>.34)return null;
        if(!water.hasChunk(tuft.getX()>>4,tuft.getZ()>>4)||!plant(water.getBlockState(tuft)))return null;
        var floor=water.getBlockState(tuft.below());
        if(!floor.is(Blocks.MUD)&&!floor.is(Blocks.DIRT)&&!floor.is(Blocks.GRAVEL)
                &&!floor.is(Blocks.SAND)&&!floor.is(Blocks.CLAY)&&!floor.is(Blocks.STONE))return null;
        // At a diagonal corner a waterlogged step can be between shell and beak.
        var origin=BlockPos.containing(feet);
        for(var p:BlockPos.betweenClosed(origin,tuft)) {
            if(p.equals(tuft))continue;
            if(!water.hasChunk(p.getX()>>4,p.getZ()>>4))return null;
            var state=water.getBlockState(p);
            if(!plant(state)&&!(state.is(Blocks.WATER)&&state.getFluidState().isSource()))return null;
        }
        return tuft;
    }
}
