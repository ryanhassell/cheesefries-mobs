package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** R301, R225, R302. THE BRANCH RAFT: the winter store, moored in the water beside the lodge.
 *
 *  R301 asks for it by name -- "it keeps a raft of cut branches beside the lodge as its winter store" -- and it is
 *  the clause that explains the whole animal. A beaver does not hibernate and it cannot get ashore under a foot of
 *  ice, so everything it eats between the freeze and the thaw is wood it cut in the autumn and pushed under the water
 *  where the ice cannot reach it. The raft is therefore not decoration beside the lodge: it is the REASON for the
 *  pond, which has to be deep enough not to freeze to the bottom, and for the felling, which has to be done before
 *  the cold.
 *
 *  A player reads that off it without being told, because the raft GROWS through the autumn ({@link #BRANCHES}) and is
 *  eaten back down through the winter, so its size says what time of year it is and how well the colony has done.
 *
 *  It floats: a flat mat two texels thick lying on the surface, waterlogged, that a player can walk over. */
public final class BranchRaftBlock extends Block implements SimpleWaterloggedBlock {
    /** How much wood is stored, one to four. Four is a colony that will get through the winter. */
    public static final int MOST=4;
    public static final IntegerProperty BRANCHES=IntegerProperty.create("branches",1,MOST);
    public static final BooleanProperty WATERLOGGED=BlockStateProperties.WATERLOGGED;
    private static final VoxelShape[] SHAPES={Block.box(0,0,0,16,2,16),Block.box(0,0,0,16,4,16),
            Block.box(0,0,0,16,6,16),Block.box(0,0,0,16,8,16)};

    public BranchRaftBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BRANCHES,1).setValue(WATERLOGGED,true));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(BRANCHES,WATERLOGGED);}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return SHAPES[state.getValue(BRANCHES)-1];
    }
    /** It is moored, not floating free: it needs water under it, which is what makes it a thing of the pond. */
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return level.getFluidState(pos.below()).is(net.minecraft.tags.FluidTags.WATER)
                ||level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,
                                               Direction direction,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        if(state.getValue(WATERLOGGED)) ticks.scheduleTick(pos,Fluids.WATER,Fluids.WATER.getTickDelay(level));
        return state.canSurvive(level,pos)?state:Blocks.AIR.defaultBlockState();
    }
    @Override protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED)?Fluids.WATER.getSource(false):super.getFluidState(state);
    }

    /** One more branch pushed under: the autumn store growing. */
    public static BlockState stock(BlockState existing,boolean wet) {
        int branches=existing.getBlock() instanceof BranchRaftBlock?existing.getValue(BRANCHES):0;
        return StreamLife.BRANCH_RAFT.defaultBlockState().setValue(BRANCHES,Math.min(MOST,branches+1)).setValue(WATERLOGGED,wet);
    }
    /** A winter mouthful taken out of it: the state to leave, or what it floated in once the store is gone -- the
     *  water it was waterlogged with, or air where it had none, never new water. */
    public static BlockState eaten(BlockState existing) {
        if(!(existing.getBlock() instanceof BranchRaftBlock)) return existing;
        int branches=existing.getValue(BRANCHES);
        if(branches>1) return existing.setValue(BRANCHES,branches-1);
        return existing.getValue(WATERLOGGED)?Blocks.WATER.defaultBlockState():Blocks.AIR.defaultBlockState();
    }
}
