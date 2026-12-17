package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** R301, R225, R302. THE GNAWED TRUNK AND THE POINTED STUMP: a beaver's work, left standing in the wood.
 *
 *  R301 asks for the felling to happen "over several passes, leaving the pointed stump and the chips", and the several
 *  passes are the half that matters. A tree that vanished in one animation would be a magic trick; a trunk with a
 *  WAIST cut into it, a little deeper every time a player comes past, is a thing happening in the world on its own
 *  time -- and a player who finds one knows a beaver is working here and can wait for it, which is exactly what R302
 *  asks an animal's work to be worth at block scale.
 *
 *  So this one block is the whole of the felling, in four states of {@link #GNAW}:
 *  <ul>
 *  <li>1 to 3: the trunk still standing, with the bark off and the waist cut in, narrowing each pass. The tree above
 *      it is untouched -- it is held up by the wood that is left.</li>
 *  <li>4: the POINTED STUMP, cut clean through, six texels high, the classic pencil point. The tree is down. This one
 *      is what outlasts the colony.</li>
 *  </ul>
 *  The shapes narrow with the state, so the waist is visible from across a clearing and the stump is unmistakable. */
public final class GnawedStumpBlock extends Block {
    /** How far through the trunk the animal has cut: 1 to 3 standing, 4 felled. */
    public static final int FELLED=4;
    public static final IntegerProperty GNAW=IntegerProperty.create("gnaw",1,FELLED);

    /** The waist narrows a pair of texels a pass, and the felled stump is six texels of pointed wood. */
    private static final VoxelShape[] SHAPES={
            Block.box(2,0,2,14,16,14),Block.box(3,0,3,13,16,13),Block.box(4,0,4,12,16,12),Block.box(3,0,3,13,6,13)};

    public GnawedStumpBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(GNAW,1));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(GNAW);}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return SHAPES[state.getValue(GNAW)-1];
    }
    /** A stump stands on the ground it grew out of. */
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return level.getBlockState(pos.below()).isSolid();
    }
    /** The next pass. {@link #FELLED} is the last, and reaching it is what drops the tree. */
    public static BlockState deeper(BlockState state) {
        int gnaw=state.getBlock() instanceof GnawedStumpBlock?state.getValue(GNAW):0;
        return StreamLife.GNAWED_STUMP.defaultBlockState().setValue(GNAW,Math.min(FELLED,gnaw+1));
    }
    public static boolean felled(BlockState state) {
        return state.getBlock() instanceof GnawedStumpBlock&&state.getValue(GNAW)>=FELLED;
    }
}
