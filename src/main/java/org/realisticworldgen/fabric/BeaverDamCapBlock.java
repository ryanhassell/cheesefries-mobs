package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** BEAVER-DAMS-V2, BV-3. THE CAP: a bundle of sticks laid on top of the dam's crest, nine sixteenths high, so the crest
 *  line is uneven the way a real dam's is (about a third of the crest cells carry one, in clusters; the spillway notch never
 *  does -- {@link org.realisticworldgen.planet.DamArc#caps}).
 *
 *  <h2>It is not a course</h2>
 *  The water level, the crest and every rule built on them still belong to the DAM blocks. A cap is DECORATION ON TOP:
 *  <ul>
 *  <li>{@link BeaverWorks#courseDone} never counts it: a cap standing at the height of the next course is a cell the course
 *      still has to fill, so {@link BeaverPond#classify} reads it as OPEN (the dam block lays over it);</li>
 *  <li>{@link BeaverPond#open} is false for it, so the pond never floods a cap and a plan that meets one treats it as wall;</li>
 *  <li>it needs a dam block (or any sturdy top) under it and pops off with it, so a dam that is breached or fails does not
 *      leave sticks hanging in the air.</li>
 *  </ul>
 *  Broken with an axe it gives one to two sticks. It has no state: nothing about a dam is remembered in its caps. */
public final class BeaverDamCapBlock extends Block {
    /** Nine sixteenths: over a half-block, so it reads as a bundle rather than a slab, and under the full block. */
    public static final VoxelShape SHAPE=Block.box(0,0,0,16,9,16);

    public BeaverDamCapBlock(Properties properties) {
        super(properties);
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {return SHAPE;}

    /** Stands on a dam block, or on anything with a sturdy top (a bank a player built the dam into). */
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        var below=level.getBlockState(pos.below());
        return below.getBlock() instanceof BeaverDamBlock||below.isFaceSturdy(level,pos.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,
                                               Direction direction,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        return state.canSurvive(level,pos)?state:Blocks.AIR.defaultBlockState();
    }
}
