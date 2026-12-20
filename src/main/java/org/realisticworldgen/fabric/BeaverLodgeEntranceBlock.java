package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;

/** RL-19a (design 3.11, LIFE-4 first half). THE WAY IN: a block of lodge with an 8x8 doorway on its FACING side, set in the
 *  dome wall one block under the surface, so a lodge has a visible door a beaver dives into (the way a bee goes into the face
 *  of a hive) and a player diving beside the lodge finds it.
 *
 *  <ul><li>FACING is the way OUT, the side the mouth is painted on; it is horizontal.</li>
 *  <li>It is ALWAYS waterlogged -- the entrance exists to be under water -- and there is no property for it: the fluid state
 *  is the water source in every state, a bucket cannot take the water out of it, and it keeps its water ticking.</li>
 *  <li>Lodge strength and lodge sound (the same stuff, {@link StreamLife#BEAVER_LODGE}), mineable with an axe; the shape is the
 *  whole cube because the mouth is a texture, so nothing but the colony's own pathing goes through it.</li></ul>
 *
 *  Nothing places it yet: RL-19b lays it where {@code layLodge} and the colony's repair list name an entrance. The lodge
 *  texture of its other five faces is the plain lodge tile, so a wall of lodge with entrances in it stays a wall. */
public final class BeaverLodgeEntranceBlock extends Block {
    public static final EnumProperty<Direction> FACING=BlockStateProperties.HORIZONTAL_FACING;
    /** Same as {@link StreamLife#BEAVER_LODGE}: the colony repairs both with the same stuff. */
    public static final float STRENGTH=2.6F;

    public BeaverLodgeEntranceBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));
    }
    /** The lodge's properties, less the id (the registry key is the caller's: the game's and a unit test's differ). */
    public static BlockBehaviour.Properties lodgeProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(STRENGTH).sound(BlockSoundSets.WOOD);
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(FACING);}
    /** A player who places it faces the wall, so the mouth looks back at the player. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state,Rotation rotation) {return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState state,Mirror mirror) {return state.rotate(mirror.getRotation(state.getValue(FACING)));}
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,
                                               Direction direction,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        ticks.scheduleTick(pos,Fluids.WATER,Fluids.WATER.getTickDelay(level));
        return super.updateShape(state,level,ticks,pos,direction,neighbourPos,neighbour,random);
    }
    @Override protected FluidState getFluidState(BlockState state) {return Fluids.WATER.getSource();}
}
