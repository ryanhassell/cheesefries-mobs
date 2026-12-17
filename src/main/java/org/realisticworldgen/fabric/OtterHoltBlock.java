package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** R365, R225. THE HOLT: the hole under a bank or a tree root that a family of otters lives in.
 *
 *  R365: "they keep a holt under a bank or a root." An otter does not build -- it takes what the river has already
 *  undercut -- so the holt is not a structure, it is an OPENING: one block of dark earth and root with a way in, set
 *  into a bank at the waterline where a root has held the soil up over a hollow.
 *
 *  That is why it is one block and not a dug tunnel. A tunnel would be a hole a player falls into and a thing that
 *  has to be dug; an opening is a mark on the bank that a player recognises, that the otters come out of and go into,
 *  and that costs a single set-block. {@link #FACING} is the way it looks, which is out over the water.
 *
 *  It is passable -- the animals go THROUGH it -- and the darkness of the hollow behind it is the model's, not a real
 *  chamber, because what matters to a player is the mark and what comes out of it.
 *
 *  R365, ADDED from play: "the river otters should do the same beehive like behavior". The holt now KEEPS its family
 *  ({@link OtterHoltBlockEntity}, on the housing {@link org.realisticworldgen.fabric.mob.Lodging} the beavers' lodge
 *  is built on): an otter that goes home goes IN, out of the world, and comes out of the mouth again at dusk. So the
 *  block has to say whether anybody is there, which {@link #HOME} does -- a holt in use shows fresh bedding in the
 *  mouth and eyes in the dark of it, and one that is empty is a dark hole -- and a comparator reads how many are in,
 *  as it reads a hive. */
public final class OtterHoltBlock extends BaseEntityBlock {
    /** Which way the mouth looks: out of the bank, over the water. */
    public static final EnumProperty<Direction> FACING=BlockStateProperties.HORIZONTAL_FACING;
    /** Whether the family is at home: set by the holt as they come and go, and drawn in the mouth. */
    public static final BooleanProperty HOME=BooleanProperty.create("home");
    /** The mouth is most of the block and the earth around it is the rest; nothing collides, because the animals go
     *  in and out of it and a player who wants to look in should be able to put their head in. */
    private static final VoxelShape SHAPE=Block.box(0,0,0,16,16,16);

    public OtterHoltBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(HOME,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(FACING,HOME);}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new OtterHoltBlockEntity(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        return level.isClientSide()?null:createTickerHelper(type,StreamLife.HOLT_ENTITY,
                org.realisticworldgen.fabric.mob.Lodging::serverTick);
    }
    /** RL-10: a silk-touch break keeps the residents in the item, so the flush on removal must know before the block goes. */
    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player) {
        org.realisticworldgen.fabric.mob.Lodging.willBreak(level,pos,player);
        return super.playerWillDestroy(level,pos,state,player);
    }
    /** RL-10: a lodge put down from an item is player-placed and shows whether its residents came with it. */
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity by,ItemStack stack) {
        super.setPlacedBy(level,pos,state,by,stack);
        if(!level.isClientSide()&&level.getBlockEntity(pos) instanceof org.realisticworldgen.fabric.mob.Lodging house) house.placedFromItem();
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) {return true;}
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos,Direction direction) {
        return level.getBlockEntity(pos) instanceof OtterHoltBlockEntity holt?holt.count():0;
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {return SHAPE;}
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return Shapes.empty();
    }
    @Override protected boolean isPathfindable(BlockState state,PathComputationType type) {return true;}
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        // A holt is cut INTO something: the bank behind it holds it up.
        return level.getBlockState(pos.relative(state.getValue(FACING).getOpposite())).isSolid();
    }
    @Override protected boolean propagatesSkylightDown(BlockState state) {return true;}
}
