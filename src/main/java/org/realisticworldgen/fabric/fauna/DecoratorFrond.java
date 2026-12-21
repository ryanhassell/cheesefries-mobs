package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Wildlife 47. A small side clipping from the base of a living stand costs no plant blocks.
 * A loose sprig or tip still follows the original mob-griefing rule. */
final class DecoratorFrond {
    private BlockPos site;
    private BlockState donor;
    private int last;

    static int cover(BlockState state) {
        if(state.is(Blocks.SEAGRASS)||state.is(Blocks.TALL_SEAGRASS))return DecoratorCrab.GRASS;
        if(state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT))return DecoratorCrab.KELP;
        return DecoratorCrab.BARE;
    }

    static boolean clipping(BlockState state) {
        return state.is(Blocks.KELP_PLANT)||state.is(Blocks.TALL_SEAGRASS);
    }

    /** Recheck the support, upper blade and donor identity through the approach and claw stroke.
     * Never turn a harmless clip into a block harvest if the plant changes under the claw. */
    boolean ready(LevelReader sea,BlockPos at,BlockState state,int worn,boolean griefing,boolean choosing,int tick) {
        int type=cover(state);
        if(type==DecoratorCrab.BARE||type==worn)return false;
        if(!choosing&&(state!=donor||!at.equals(site)||tick-last>1))return false;
        if(!sea.hasChunkAt(at))return false;
        if(clipping(state)) {
            var below=at.below();
            if(!sea.getBlockState(below).isFaceSturdy(sea,below,Direction.UP))return false;
            var above=sea.getBlockState(at.above());
            if(type==DecoratorCrab.KELP) {
                if(!above.is(Blocks.KELP_PLANT)&&!above.is(Blocks.KELP))return false;
            } else if(state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)!=DoubleBlockHalf.LOWER
                    ||!above.is(Blocks.TALL_SEAGRASS)
                    ||above.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)!=DoubleBlockHalf.UPPER)return false;
        } else if(!griefing)return false;
        if(choosing)site=at.immutable();
        donor=state;
        last=tick;
        return true;
    }

    /** Called once at contact. Only a detached sprig or a growing tip may cost a block. */
    int take(LevelAccessor sea,BlockPos at,BlockState state,boolean griefing,int tick) {
        if(donor!=state||!at.equals(site)||last!=tick)return DecoratorCrab.BARE;
        donor=null;
        if(!sea.hasChunkAt(at)||sea.getBlockState(at)!=state)return DecoratorCrab.BARE;
        if(!clipping(state)&&(!griefing||!sea.setBlock(at,Blocks.WATER.defaultBlockState(),3)))
            return DecoratorCrab.BARE;
        return cover(state);
    }
}
