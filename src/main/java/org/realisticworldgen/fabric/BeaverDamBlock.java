package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/** R301, R225, R302. THE DAM: logs and mud across a channel, and the only thing holding the pond up.
 *
 *  <h2>The dam IS the save file</h2>
 *  There is no block entity here and no world-saved data anywhere in this mod, and the dam does not need either,
 *  because everything a colony has to remember about its dam is a fact about the dam a player can see:
 *  <ul>
 *  <li>the CREST is the top of the built wall -- read by looking up the column;</li>
 *  <li>{@link #TOWARD} is which side the pond is on, set when the first block goes down and copied into every block
 *      of the line, so a broken dam still knows which way its own water lay;</li>
 *  <li>{@link #KEYSTONE} marks the one block in the middle of the line, at the bed, that the colony's bookkeeping
 *      hangs off;</li>
 *  <li>{@link #LOGS} on that keystone is how much wood has gone into the course being built, which a player can read
 *      off it;</li>
 *  <li>{@link #FAILING} is a dam nobody is maintaining any more: it random-ticks itself apart, which is R301's
 *      "the dam fails, the pond drains";</li>
 *  <li>{@link #WATERLOGGED} is the stream the block was laid into: a course of dam is built across standing water,
 *      and a block that took the place of water gives it back when it comes out, so a dam that is gone leaves the
 *      stream as it found it rather than a row of holes the stream runs into.</li>
 *  </ul>
 *  Block states are saved with the chunk for nothing and are visible in the world, which makes this both the cheapest
 *  and the most honest place for the state to live: the dam in the world IS the dam.
 *
 *  <h2>Breaking it drains the pond, at once and without a tick to wait for</h2>
 *  R301 requires it in as many words, and {@link #affectNeighborsAfterRemoval} does it on the tick the block comes
 *  out: the water standing above the gap, over the whole basin the plan finds, goes. A player who wants their valley
 *  back opens a hole and the pond runs out of it -- and the colony will come and shut it again, which is the other
 *  half of R301 and is {@link org.realisticworldgen.fabric.mob.WorksGoal}'s. */
public final class BeaverDamBlock extends Block implements SimpleWaterloggedBlock {
    /** Which way the pond lies: upstream, set once by the beaver that laid the first block. */
    public static final EnumProperty<Direction> TOWARD=BlockStateProperties.HORIZONTAL_FACING;
    /** The one block of the line the colony's bookkeeping hangs off: the middle of the dam, at the bed. */
    public static final BooleanProperty KEYSTONE=BooleanProperty.create("keystone");
    /** A dam nobody maintains. It comes apart on its own and takes the pond with it. */
    public static final BooleanProperty FAILING=BooleanProperty.create("failing");
    /** Logs carried into the course being built, on the keystone only, capped at fifteen. Bookkeeping and a thing to
     *  look at: what actually raises the crest is the COURSE BEING FINISHED bank to bank
     *  ({@link BeaverWorks#courseDone}), so a wide channel costs more wood than a narrow one without any constant
     *  anywhere having to say so. */
    public static final IntegerProperty LOGS=IntegerProperty.create("logs",0,15);
    /** Whether it was laid into standing water, which it gives back when it comes out. A full block: its water never
     *  runs while it stands. */
    public static final BooleanProperty WATERLOGGED=BlockStateProperties.WATERLOGGED;

    /** One in this many random ticks takes a block out of a failing dam. At vanilla's rate that is a dam coming apart
     *  over a few in-game days: slow enough that a player who sees it go can watch, fast enough to be a thing that
     *  happens in a session. */
    public static final int FAIL_ODDS=6;

    public BeaverDamBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TOWARD,Direction.NORTH)
                .setValue(KEYSTONE,false).setValue(FAILING,false).setValue(LOGS,0).setValue(WATERLOGGED,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(TOWARD,KEYSTONE,FAILING,LOGS,WATERLOGGED);
    }
    @Override protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED)?Fluids.WATER.getSource(false):super.getFluidState(state);
    }
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,
                                               Direction direction,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        if(state.getValue(WATERLOGGED)) ticks.scheduleTick(pos,Fluids.WATER,Fluids.WATER.getTickDelay(level));
        return super.updateShape(state,level,ticks,pos,direction,neighbourPos,neighbour,random);
    }
    @Override protected boolean isRandomlyTicking(BlockState state) {return state.getValue(FAILING);}

    /** A failing dam comes apart. Each block that goes takes the water above it with it, through the ordinary removal
     *  path, so an abandoned pond drains exactly the way a broken one does and there is one piece of code for both. */
    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        if(!state.getValue(FAILING)||random.nextInt(FAIL_ODDS)!=0) return;
        level.destroyBlock(pos,false);
    }

    /** THE BREACH. A dam block out of the wall -- by a player, by a failure, by anything -- and the water standing
     *  over the gap goes, across the whole basin. Bounded by {@link BeaverPond}'s own plan, which is at most nine
     *  hundred columns and forty blocks of reach, and run once rather than left to the fluid to find its way out.
     *
     *  It goes DOWN TO THE WATER ON THE OTHER SIDE and no further: a pond drains through a gap to the level of whatever
     *  stands below the dam, and where the stream below stands as high as the gap, the gap itself is that water --
     *  closed with it, level on both sides, rather than left as a hole both waters run into. And nothing the drain
     *  leaves above that level runs ({@link BeaverPond#settle}). */
    @Override protected void affectNeighborsAfterRemoval(BlockState state,ServerLevel level,BlockPos pos,boolean movedByPiston) {
        var toward=state.getValue(TOWARD);
        int crest=crestAbove(level,pos);
        if(crest<=pos.getY()) crest=pos.getY();
        // The arch this block belongs to: the keystone found round it, and the seeded shape of that keystone. Where no
        // keystone stands any more the old rule is kept -- the removed block as the origin of a straight dam.
        var key=state.getValue(KEYSTONE)?pos:keystone(level,pos,toward);
        var origin=key!=null?key:pos;
        int shape=key!=null?BeaverPond.defaultShape(key):org.realisticworldgen.planet.DamArc.DamShape.STRAIGHT.pack();
        var plan=BeaverPond.basin(level,origin,toward,shape,crest);
        // Everything above the hole, all of it at once: a hole in a dam is not a slow leak. But NOT the stream the dam
        // was built on: the bottom course stands in the stream's own water, and a hole there lets the POND out and
        // leaves the stream running, so the drain stops at the level of the lowest course still standing under it.
        int bottom=pos.getY();
        while(level.getBlockState(new BlockPos(pos.getX(),bottom-1,pos.getZ())).getBlock() instanceof BeaverDamBlock) bottom--;
        int outside=below(level,pos,toward,crest);
        int downTo=Math.max(Math.max(pos.getY()-1,bottom),outside);
        BeaverPond.drain(level,plan,downTo);
        // The gap, where the water below stands as high as it: that water, laid only where it would stand.
        for(int y=pos.getY();y<=Math.min(downTo,crest);y++) {
            var at=new BlockPos(pos.getX(),y,pos.getZ());
            var there=level.getBlockState(at);
            if(!there.isAir()&&!(there.is(Blocks.WATER)&&!there.getFluidState().isSource())) continue;
            if(!RunningWater.loaded(level,at)||RunningWater.wouldRun(level,at)) break;
            level.setBlock(at,Blocks.WATER.defaultBlockState(),Block.UPDATE_ALL);
        }
        // R301's last clause. A FAILING dam that has just lost its last block is a colony's whole life ending, and
        // what it leaves is the meadow. Only a failing one: a player who knocks a hole in a live dam drains the pond
        // and gets it back when the beavers shut the gap, which is the repair half of the requirement.
        if(!state.getValue(FAILING)) return;
        if(anyLeft(level,pos,origin,toward,shape)) return;
        BeaverWorks.meadow(level,origin,toward,shape,crest,level.getRandom());
    }

    /** The top of the standing water just below the dam at a gap -- the column on the downstream side of it -- at or
     *  over the gap's own height, or {@link Integer#MIN_VALUE} where the water there stands lower (the usual case: a
     *  stream falls away below its dam). Never reads an unloaded chunk. */
    private static int below(ServerLevel level,BlockPos gap,Direction toward,int crest) {
        var down=gap.relative(toward.getOpposite());
        if(!level.hasChunkAt(down)) return Integer.MIN_VALUE;
        for(int y=crest;y>=gap.getY();y--)
            if(level.getFluidState(down.atY(y)).isSourceOfType(Fluids.WATER)) return y;
        return Integer.MIN_VALUE;
    }

    /** Whether any of this dam is still standing. Walked over the arch's own cells and up its own courses, which is at
     *  most a nineteen-column, seven-course box and is read once, on the tick the last block of a failed dam comes out. */
    private static boolean anyLeft(ServerLevel level,BlockPos from,BlockPos origin,Direction toward,int shape) {
        var cells=org.realisticworldgen.planet.DamArc.course(org.realisticworldgen.planet.DamArc.DamShape.unpack(shape),
                BeaverPond.DAM_WIDE,(s,v)->org.realisticworldgen.planet.DamArc.OPEN);
        for(int course=-BeaverPond.RAISE_MOST;course<=BeaverPond.RAISE_MOST;course++)
            for(var cell:cells) {
                var at=BeaverPond.cellAt(origin,toward,from.getY()+course,cell);
                if(level.getBlockState(at).getBlock() instanceof BeaverDamBlock) return true;
            }
        return false;
    }

    /** The top of the built wall in this column: how high the dam has actually been raised here. */
    public static int crestAbove(net.minecraft.world.level.LevelReader level,BlockPos pos) {
        int y=pos.getY();
        for(int up=1;up<=BeaverPond.RAISE_MOST+1;up++) {
            if(!level.getBlockState(pos.above(up)).getBlock().equals(StreamLife.BEAVER_DAM)) break;
            y=pos.getY()+up;
        }
        return y;
    }
    /** The keystone of the dam this block belongs to, or null: searched over the cells an arch can put this block at
     *  (up to {@link BeaverPond#DAM_WIDE} along, and from a lean's {@code -5} to a bow's {@code 9} downstream), and down
     *  to the bed, and no further than a dam is wide. */
    public static BlockPos keystone(net.minecraft.world.level.LevelReader level,BlockPos from,Direction toward) {
        int tx=toward.getStepX(),tz=toward.getStepZ();
        for(int down=0;down<=BeaverPond.RAISE_MOST;down++)
            for(int s=-BeaverPond.DAM_WIDE;s<=BeaverPond.DAM_WIDE;s++) for(int v=-5;v<=9;v++) {
                // the keystone K sits at pos - (a*s - t*v) when pos is the cell (s,v) of K's own dam
                int x=from.getX()-org.realisticworldgen.planet.DamArc.x(0,tx,tz,s,v),z=from.getZ()-org.realisticworldgen.planet.DamArc.z(0,tx,tz,s,v);
                var at=new BlockPos(x,from.getY()-down,z);
                var state=level.getBlockState(at);
                if(state.getBlock().equals(StreamLife.BEAVER_DAM)&&state.getValue(KEYSTONE)&&state.getValue(TOWARD)==toward) return at;
            }
        return null;
    }
}
