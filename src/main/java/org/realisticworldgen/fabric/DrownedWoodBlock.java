package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/** R301, R225. DROWNED WOOD: a tree that a beaver pond stood in until it died, left grey and standing.
 *
 *  R301 asks for exactly this -- the pond "drowns the trees standing in it and leaves them dead and grey" -- and it is
 *  the one block here that has to be its own rather than a vanilla one, because nothing vanilla is honest to it.
 *  Stripped log is pale and alive; a dead bush is a shrub; a bare oak trunk reads as a tree somebody took the leaves
 *  off. A drowned stand is silver-grey, checked and barkless, and it stands in the water for years: it is the most
 *  recognisable thing about a beaver pond seen from a distance, and it OUTLASTS the pond, so a meadow with grey poles
 *  standing in it is a beaver meadow and a player can read that off the land.
 *
 *  Waterloggable, because half of it is under the pond that killed it. A pillar, because it was a trunk. */
public final class DrownedWoodBlock extends RotatedPillarBlock implements SimpleWaterloggedBlock {
    public static final BooleanProperty WATERLOGGED=BlockStateProperties.WATERLOGGED;

    public DrownedWoodBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS,Direction.Axis.Y).setValue(WATERLOGGED,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(AXIS,WATERLOGGED);}
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,
                                               Direction direction,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        if(state.getValue(WATERLOGGED)) ticks.scheduleTick(pos,Fluids.WATER,Fluids.WATER.getTickDelay(level));
        return super.updateShape(state,level,ticks,pos,direction,neighbourPos,neighbour,random);
    }
    @Override protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED)?Fluids.WATER.getSource(false):super.getFluidState(state);
    }
}
