package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One or two naturally shed antlers. */
public class DenScatterBlock extends Block {
    public static final EnumProperty<Direction> FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty AMOUNT_4=IntegerProperty.create("amount",1,4);
    public static final IntegerProperty AMOUNT_3=IntegerProperty.create("amount",1,3);
    public static final IntegerProperty AMOUNT_2=IntegerProperty.create("amount",1,2);

    /** A decal is one to two texels deep: one for a pair, two for a heap. */
    private static final VoxelShape THIN=Block.box(0,0,0,16,1,16),HEAP=Block.box(0,0,0,16,2,16);

    public DenScatterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(amountProperty(),1));
    }

    /** The up-to-two flavour (antler sheds). */
    public static final class Two extends DenScatterBlock {
        public Two(Properties properties) {super(properties);}
        @Override public IntegerProperty amountProperty() {return AMOUNT_2;}
    }

    /** The amount property of this block; overridden by the narrower flavours. It returns a static, so it is safe to call
     *  while the state definition is being built. */
    public IntegerProperty amountProperty() {return AMOUNT_4;}
    public int max() {return amountProperty().getPossibleValues().size();}

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING,amountProperty());
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return state.getValue(amountProperty())>2?HEAP:THIN;
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return Shapes.empty();
    }
    /** It lies on a floor that can hold it up. */
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        var below=pos.below();
        return level.getBlockState(below).isFaceSturdy(level,below,Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,
                                               Direction direction,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        return state.canSurvive(level,pos)?state:Blocks.AIR.defaultBlockState();
    }
    /** Another of the same item, used on a cell that has some, adds to it, up to the most. */
    @Override protected boolean canBeReplaced(BlockState state,BlockPlaceContext context) {
        return !context.isSecondaryUseActive()&&context.getItemInHand().is(asItem())&&state.getValue(amountProperty())<max()
                ||super.canBeReplaced(state,context);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var existing=context.getLevel().getBlockState(context.getClickedPos());
        if(existing.is(this)) return existing.setValue(amountProperty(),Math.min(max(),existing.getValue(amountProperty())+1));
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }
    @Override protected boolean isPathfindable(BlockState state,PathComputationType type) {return true;}
}
