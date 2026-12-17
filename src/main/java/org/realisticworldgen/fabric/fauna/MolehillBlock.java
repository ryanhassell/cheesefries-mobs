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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Consumer;

/** SMALL FAUNA 2.6 (SF2-12). A MOLEHILL: loose dark earth pushed up from a mole's run, 3, 5 or 7 texels high ({@link #LAYERS} 1 to 3).
 *
 *  The only block this program changes the world with, and a sign rather than a feature: {@link MoleWorks} lays a few across a
 *  meadow, only with {@code mobGriefing} on, never over a plant, farmland or a path, and a random tick takes one away again with a
 *  chance of one in {@link #DECAY_ONE_IN} (a random tick reaches a block about every 1365 ticks, so a hill lasts about three game
 *  days). It stands IN the air cell above the ground and never touches the ground block under it, so what is left when it goes is
 *  the grass it sat on. It drops nothing, any block placed into its cell replaces it, and a player or a mob walks over it (7 texels
 *  is under the step height). */
public final class MolehillBlock extends Block {
    public static final IntegerProperty LAYERS=IntegerProperty.create("layers",1,3);
    /** One random tick in this many removes a hill: 1 in 50 (design 2.6). */
    public static final int DECAY_ONE_IN=50;
    /** Height in texels of 1, 2 and 3 layers. */
    public static final int[] TEXELS={3,5,7};
    private static final VoxelShape[] SHAPES={
            Block.box(0,0,0,16,TEXELS[0],16),Block.box(0,0,0,16,TEXELS[1],16),Block.box(0,0,0,16,TEXELS[2],16)};

    public MolehillBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAYERS,1));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(LAYERS);}

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return SHAPES[state.getValue(LAYERS)-1];
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return SHAPES[state.getValue(LAYERS)-1];
    }
    @Override protected boolean isPathfindable(BlockState state,PathComputationType type) {return type==PathComputationType.LAND;}

    /** It stands on something firm and goes when that is taken away. */
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,
                                               Direction direction,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        return state.canSurvive(level,pos)?state:Blocks.AIR.defaultBlockState();
    }

    // ---------------------------------------------------------------- decay

    @Override protected boolean isRandomlyTicking(BlockState state) {return true;}
    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        decay(level,pos,random,hill->MoleWorksSavedData.of(level).hills().remove(hill));
    }

    /** Whatever takes the hill's block away (a player, a piston, fire, water, a block placed into the cell, or its own decay) leaves the
     *  level's list at once, so a broken hill is not counted as a ghost until the next look. A same-block state change does not call this. */
    @Override protected void affectNeighborsAfterRemoval(BlockState state,ServerLevel level,BlockPos pos,boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state,level,pos,movedByPiston);
        MoleWorksSavedData.of(level).hills().remove(pos);
    }

    /** Whether one random tick takes the hill: one in {@link #DECAY_ONE_IN}. */
    public static boolean decays(RandomSource random) {return random.nextInt(DECAY_ONE_IN)==0;}

    /** One random tick of a hill at {@code pos}: with the decay chance the hill's own cell goes (no particle, no drop), and
     *  {@code forget} is told so the level's list drops it. The block under it is not read, let alone written. Returns whether it went. */
    public static boolean decay(Level level,BlockPos pos,RandomSource random,Consumer<BlockPos> forget) {
        if(!decays(random)) return false;
        if(level.getBlockState(pos).getBlock() instanceof MolehillBlock) level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
        forget.accept(pos);
        return true;
    }
}
