package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** R365, R225, R302. THE SLIDE: a worn chute of bare wet mud down a bank, cut by otters going down it over and over.
 *
 *  R365 is unusually specific about why this block exists, and it is worth quoting because it is the whole design:
 *  the otter "slides -- again and again, on its belly, down the same muddy bank into the water, FOR NO REASON BUT THAT
 *  IT WANTS TO. The slide is real: a worn chute in the bank that stays there, WHICH A PLAYER FINDS AND CAN USE
 *  THEMSELVES."
 *
 *  Three things follow, and all three are in this block:
 *  <ul>
 *  <li><b>It is worn, not placed.</b> {@link #WEAR} runs 1 to 3 and deepens every time an otter goes down it. A fresh
 *      chute is a scuff in the grass; an old one is a bare mud groove with the turf gone from both sides. A player can
 *      tell how long a family has lived on this bank by looking at it.</li>
 *  <li><b>It stays.</b> Nothing removes it but a player. It is the mark R302 asks an animal's work to leave, and the
 *      only reason to make it a block rather than an animation.</li>
 *  <li><b>A PLAYER CAN USE IT.</b> The friction is ice's, so anything that steps on a chute keeps going, and the
 *      chute is laid down a bank into water -- so a player who finds one has found a fast way down to the river and a
 *      soft landing. That is R302's "use" for this animal, and it is a use a player can reach without killing
 *      anything, which is the kind this mod prefers.</li>
 *  </ul>
 *  {@link #DOWNHILL} is the way the chute runs, so a worn groove is drawn along the line the animals take rather than
 *  square to the world, and so the model can dig the groove into the right two edges. */
public final class MudChuteBlock extends Block {
    public static final int MOST=3;
    /** How worn the chute is: 1 a scuff, 3 bare mud with the banks gone. */
    public static final IntegerProperty WEAR=IntegerProperty.create("wear",1,MOST);
    /** The way the chute runs, which is downhill toward the water. */
    public static final EnumProperty<Direction> DOWNHILL=BlockStateProperties.HORIZONTAL_FACING;

    /** Friction. Vanilla's ice is .98 and packed ice .98; a wet mud chute is a shade less slippery than ice and a
     *  great deal more so than grass, which is the whole of what a slide is. */
    public static final float SLIP=.955F;
    /** The groove: the top two texels of the block are worn away, which is why an animal and a player sit IN it. */
    private static final VoxelShape SHAPE=Block.box(0,0,0,16,14,16);

    public MudChuteBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WEAR,1).setValue(DOWNHILL,Direction.NORTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(WEAR,DOWNHILL);}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {return SHAPE;}
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {return SHAPE;}

    /** A body on a chute is pushed the way the chute runs as well as being unable to stop, so a slide is a slide
     *  rather than a patch of ice: the push is small and only downhill, and it is the same push whether the body on it
     *  is an otter or a player. It is applied on the CLIENT too, so a player's own movement is not fought by the
     *  server correcting it back. */
    @Override public void stepOn(Level level,BlockPos pos,BlockState state,Entity entity) {
        var way=state.getValue(DOWNHILL);
        entity.setDeltaMovement(entity.getDeltaMovement().add(way.getStepX()*.035,0,way.getStepZ()*.035));
    }

    /** One more slide down it. Deepens to {@link #MOST} and then stays: a chute does not become a canyon. */
    public static BlockState worn(BlockState existing,Direction downhill) {
        if(existing.getBlock() instanceof MudChuteBlock)
            return existing.setValue(WEAR,Math.min(MOST,existing.getValue(WEAR)+1));
        return StreamLife.MUD_CHUTE.defaultBlockState().setValue(WEAR,1).setValue(DOWNHILL,downhill);
    }
    /** Ground a chute can be worn into: soil and its relatives, and not stone, because a chute is mud. */
    public static boolean wearable(BlockState state) {
        // #substrate_overworld and not #dirt: on 26.3 a grass bank is not dirt, and a grass bank is where a chute is.
        return state.is(net.minecraft.tags.BlockTags.SUBSTRATE_OVERWORLD)||state.is(net.minecraft.world.level.block.Blocks.MUD)
                ||state.is(net.minecraft.world.level.block.Blocks.CLAY)||state.is(net.minecraft.tags.BlockTags.SAND)
                ||state.is(WorldgenContent.CHURNED_EARTH)||state.getBlock() instanceof GreyMudBlock;
    }
    @Override protected boolean isRandomlyTicking(BlockState state) {return false;}
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return level.getBlockState(pos.below()).isSolid();
    }
    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {}
}
