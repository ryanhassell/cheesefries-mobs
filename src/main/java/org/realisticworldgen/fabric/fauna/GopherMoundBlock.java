package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Consumer;

/** PROSPECTING FAUNA 2 (PF-D2b). A POCKET GOPHER MOUND: a fan of fresh spoil with a plugged hole, 3, 5 or 7 texels high ({@link #LAYERS}), its tile the
 *  colour of the rock the gopher dug through ({@link #ROCK}, seven values) and, when that block was an ore, with typed chips in it ({@link #CHIPS}).
 *  Laid by {@link GopherWorks} (only with {@code mobGriefing} on, never over a plant, farmland or a path), read once at laying by {@link GopherSpoil}.
 *
 *  Built like the molehill (it stands in the air cell above the ground, decays at one random tick in {@link MolehillBlock#DECAY_ONE_IN}, is replaced
 *  by any block placed into its cell, and is walked over), but its loot table is the family's cobble at a low chance and never an ore. */
public final class GopherMoundBlock extends Block {
    public static final EnumProperty<GopherSpoil.Rock> ROCK=EnumProperty.create("rock",GopherSpoil.Rock.class);
    public static final EnumProperty<GopherSpoil.Chips> CHIPS=EnumProperty.create("chips",GopherSpoil.Chips.class);
    public static final IntegerProperty LAYERS=IntegerProperty.create("layers",1,3);
    public static final int[] TEXELS=MolehillBlock.TEXELS;
    private static final VoxelShape[] SHAPES={Block.box(0,0,0,16,TEXELS[0],16),Block.box(0,0,0,16,TEXELS[1],16),Block.box(0,0,0,16,TEXELS[2],16)};

    public GopherMoundBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ROCK,GopherSpoil.Rock.EARTH).setValue(CHIPS,GopherSpoil.Chips.NONE).setValue(LAYERS,1));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(ROCK,CHIPS,LAYERS);}

    /** The state a reading and a height make. */
    public BlockState stateOf(GopherSpoil.Reading reading,int layers) {
        return defaultBlockState().setValue(ROCK,reading.rock()).setValue(CHIPS,reading.chips()).setValue(LAYERS,layers);
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {return SHAPES[state.getValue(LAYERS)-1];}
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {return SHAPES[state.getValue(LAYERS)-1];}
    @Override protected boolean isPathfindable(BlockState state,PathComputationType type) {return type==PathComputationType.LAND;}

    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,
                                               Direction direction,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        return state.canSurvive(level,pos)?state:Blocks.AIR.defaultBlockState();
    }

    @Override protected boolean isRandomlyTicking(BlockState state) {return true;}
    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        decay(level,pos,random,mound->GopherWorksSavedData.of(level).mounds().remove(mound));
    }
    @Override protected void affectNeighborsAfterRemoval(BlockState state,ServerLevel level,BlockPos pos,boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state,level,pos,movedByPiston);
        GopherWorksSavedData.of(level).mounds().remove(pos);
    }

    /** One random tick of a mound at {@code pos}: with the molehill's chance the cell goes (no particle, no drop) and {@code forget} is told. */
    public static boolean decay(Level level,BlockPos pos,RandomSource random,Consumer<BlockPos> forget) {
        if(!MolehillBlock.decays(random)) return false;
        if(level.getBlockState(pos).getBlock() instanceof GopherMoundBlock) level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
        forget.accept(pos);
        return true;
    }
}
