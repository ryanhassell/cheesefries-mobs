package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.13 (SF-13). The sculpin's rules as plain functions of numbers and a block reader, so a test reads each one
 *  without an entity: how long it holds, how far it hops, the arc of a hop, what is a refuge, and whether a hop has water and a
 *  bed at the other end.
 *
 *  <h2>The law of the bed</h2>
 *  A sculpin is bed-bound ({@code FoodWeb.bottomBound}). It never swims: it sits, then skips along the bed in a short hop, then sits
 *  again. Its height over the bed is {@link #HOVER} at rest and {@link #HOP_LIFT} more at the top of a hop, so it is NEVER more than
 *  {@link #MAX_ABOVE_BED} (one block) above the bed beneath it; {@link #arc} is the only thing that lifts it and it is bounded. */
public final class SculpinRules {
    private SculpinRules() {}

    /** How hard the river pushes it: a bed animal, .05 like the crayfish (design 2.2). */
    public static final double COUPLING=.05D;
    /** Hitbox (design 2.1: .35 x .2, 7 texels). */
    public static final float WIDTH=.35F,HEIGHT=.2F;
    /** The longest it may ever be over the bed under it (blocks): the law the tests hold it to. */
    public static final double MAX_ABOVE_BED=1.0D;
    /** The gap it keeps over the bed at rest, and the extra height at the top of a hop (blocks). */
    public static final double HOVER=.02D,HOP_LIFT=.28D;
    /** A hop: 0.5 to 1.5 blocks long, in this many ticks. */
    public static final double HOP_MIN=.5D,HOP_MAX=1.5D;
    public static final int HOP_TICKS=8;
    /** Still for 40 to 200 ticks between hops (pectorals spread flat). */
    public static final int HOLD_MIN=40,HOLD_MAX=200;
    /** A flight from an otter, a trout, a heron or a hand: a dart along the bed. Ticks, blocks a tick, the arc's lift. */
    public static final int FLEE_FOR=10;
    public static final double FLEE_SPEED=.14D,FLEE_LIFT=.12D;
    /** The widest band of bed heights one hop may pass over, start to end (blocks: a slab's worth, so with its arc it is still
     *  under {@link #MAX_ABOVE_BED}), the spacing of the bed reads along a hop, and how far under it the bed search goes. A
     *  whole-block step is not a hop; it turns another way. A dart (flee) stays within a quarter block of where it started. */
    public static final double STEP=.5D,SAMPLE=.25D,FLEE_BAND=.25D;
    /** Half its footprint (a hair inside the hitbox, so a fish hugging a wall does not count the wall): its four corners and its
     *  centre are the places whose bed it rides, so a stone's corner never clips it off its line. */
    public static final double HALF=.17D;
    /** Half its width plus a hair: the swept box of a hop. */
    public static final double BODY=.18D;
    /** The height cap the law is enforced at, a tenth under {@link #MAX_ABOVE_BED} (gravity and drag stay under the line). */
    public static final double CAP=.9D;
    public static final int BED_REACH=4;
    /** Headings tried for one hop (every 45 degrees from a random start), and how far (columns) it looks for a stone to shelter by. */
    public static final int HEADINGS=8,COVER_REACH=6;
    /** The fastest the pectorals spread or fold, a tick (0..1). */
    public static final float FIN_RATE=.08F;

    // ---------------------------------------------------------------- numbers

    /** Ticks of stillness before the next hop, 40 to 200. */
    public static int holdTicks(RandomSource random) {return HOLD_MIN+random.nextInt(HOLD_MAX-HOLD_MIN+1);}
    /** Blocks the next hop covers, 0.5 to 1.5. */
    public static double hopLength(RandomSource random) {return HOP_MIN+random.nextDouble()*(HOP_MAX-HOP_MIN);}
    /** The height of the arc {@code tick} ticks into a hop of {@link #HOP_TICKS}: 0 at both ends, {@code lift} at the top. */
    public static double arc(int tick,double lift) {
        return lift*Math.sin(Math.PI*Math.clamp(tick/(double)HOP_TICKS,0D,1D));
    }
    /** The vertical velocity that reaches {@code want} from {@code y}: eased, up at most a fifth of a block a tick (it holds the
     *  bed, it never climbs the water), down at most a quarter (it drops back to the bed at once if something moved it off). */
    public static double vertical(double want,double y) {return Math.clamp((want-y)*.5,-.25D,.2D);}
    /** The pectoral spread one tick on: spread flat while still, folded back while it moves. */
    public static float fins(float fins,boolean still) {
        return Math.clamp(fins+Math.clamp((still?1F:0F)-fins,-FIN_RATE,FIN_RATE),0F,1F);
    }

    // ---------------------------------------------------------------- refuge

    // As for flounder, optional rock tags must not initialize Worldgen block registrations.
    private static final TagKey<Block> ROCKS=TagKey.create(Registries.BLOCK,Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"rocks"));
    private static final TagKey<Block> GRAVELS=TagKey.create(Registries.BLOCK,Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"gravels"));

    static boolean stone(BlockState state) {
        return state.is(Blocks.STONE)||state.is(Blocks.COBBLESTONE)||state.is(Blocks.MOSSY_COBBLESTONE)
                ||state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(ROCKS);
    }
    /** A stone, cobble or gravel block: what it shelters by (design 2.13). */
    public static boolean isRock(BlockState state) {
        return stone(state)||state.is(Blocks.GRAVEL)||state.is(GRAVELS);
    }
    /** Whether the water cell {@code cell} (the cell just over the bed) is a refuge: a stone, cobble or gravel block stands in one
     *  of the four neighbouring cells at its own height, i.e. rises from the bed beside it. A flat stone bed alone is no shelter. */
    public static boolean cover(BlockGetter level,BlockPos cell) {
        for(var d:Direction.Plane.HORIZONTAL) {
            var side=cell.relative(d);
            if(level instanceof LevelReader reader&&!reader.hasChunkAt(side)) continue;
            if(isRock(level.getBlockState(side))) return true;
        }
        return false;
    }
    /** The direction (radians, atan2(dz,dx)) from {@code cell} to the nearest rock standing at its height within
     *  {@link #COVER_REACH} columns, or NaN when there is none. Reads at most 169 columns at two heights, once per hop decision. */
    public static double towardCover(BlockGetter level,BlockPos cell) {
        if(level instanceof LevelReader reader&&!reader.hasChunksAt(cell.offset(-COVER_REACH,0,-COVER_REACH),
                cell.offset(COVER_REACH,0,COVER_REACH))) return Double.NaN;
        double best=Double.MAX_VALUE,heading=Double.NaN;
        var m=new BlockPos.MutableBlockPos();
        for(int dx=-COVER_REACH;dx<=COVER_REACH;dx++) for(int dz=-COVER_REACH;dz<=COVER_REACH;dz++) {
            if(dx==0&&dz==0) continue;
            int d2=dx*dx+dz*dz;
            if(d2>=best) continue;
            if(isRock(level.getBlockState(m.set(cell.getX()+dx,cell.getY(),cell.getZ()+dz)))
                    ||isRock(level.getBlockState(m.set(cell.getX()+dx,cell.getY()+1,cell.getZ()+dz)))) {
                best=d2;heading=Math.atan2(dz,dx);
            }
        }
        return heading;
    }

    // ---------------------------------------------------------------- the bed under a point

    /** The top of the first collidable block under (x, z), searched from {@code fromY} + .6 down {@link #BED_REACH} blocks, or NaN. */
    public static double bedTop(BlockGetter level,double x,double fromY,double z) {
        var m=BlockPos.containing(x,fromY+.6,z).mutable();
        for(int i=0;i<=BED_REACH;i++) {
            var state=level.getBlockState(m);
            var shape=state.getCollisionShape(level,m);
            if(!shape.isEmpty()) return m.getY()+shape.max(Direction.Axis.Y);
            m.move(Direction.DOWN);
        }
        return Double.NaN;
    }
    /** The highest bed under the fish's footprint at (x, z): the max of {@link #bedTop} at its centre and its four corners, so it
     *  rides over what its body would touch. NaN when its centre has no bed in reach (a corner with none is left out). */
    public static double bedUnder(BlockGetter level,double x,double fromY,double z) {
        double best=bedTop(level,x,fromY,z);
        if(Double.isNaN(best)) return best;
        for(int dx=-1;dx<=1;dx+=2) for(int dz=-1;dz<=1;dz+=2) {
            double px=x+dx*HALF,pz=z+dz*HALF;
            // A cancelled hop can stop with one fin across a chunk edge. A corner with
            // no loaded bed is optional. Skip duplicate reads inside the centre column too.
            int cx=(int)Math.floor(x),cz=(int)Math.floor(z),fx=(int)Math.floor(px),fz=(int)Math.floor(pz);
            if(cx==fx&&cz==fz) continue;
            if(((cx>>4)!=(fx>>4)||(cz>>4)!=(fz>>4))&&level instanceof LevelReader reader
                    &&!reader.hasChunk(fx>>4,fz>>4)) continue;
            double b=bedTop(level,px,fromY,pz);
            if(!Double.isNaN(b)&&b>best) best=b;
        }
        return best;
    }
    /** Whether a sculpin can sit at (x, z) after coming from a bed whose top is {@code bedFrom}: there is a bed within
     *  {@code band} of it, and water on it. */
    public static boolean canSitAt(BlockGetter level,double x,double fromY,double z,double bedFrom,double band) {
        double bed=bedUnder(level,x,fromY,z);
        if(Double.isNaN(bed)||Math.abs(bed-bedFrom)>band+1e-6) return false;
        return level.getFluidState(BlockPos.containing(x,bed+.1,z)).is(FluidTags.WATER);
    }
    public static boolean canSitAt(BlockGetter level,double x,double fromY,double z,double bedFrom) {
        return canSitAt(level,x,fromY,z,bedFrom,STEP);
    }
    /** Whether a hop from (x, z) at {@code heading} (radians) for {@code length} blocks keeps to water over a bed the whole way
     *  ({@code bedFrom} is {@link #bedUnder} the start):
     *  <ul><li>the bed under its footprint is read every {@link #SAMPLE} blocks along it (and at its end), each sample has water on
     *  it, and the highest and lowest bed of the whole path, the start included, are within {@link #STEP} of each other. That band
     *  is what keeps the law of the bed (it rides between the highest bed it passes and its arc);</li>
     *  <li>between two samples the box its body sweeps, from the higher of the two beds up, touches no block: a stone's corner never
     *  clips it, so it lands where the hop says (the refuge rule depends on that).</li></ul> */
    public static boolean canHop(CollisionGetter level,double x,double fromY,double z,double bedFrom,double heading,double length) {
        double c=Math.cos(heading),s=Math.sin(heading),lo=bedFrom,hi=bedFrom,lastX=x,lastZ=z,lastBed=bedFrom;
        if(level instanceof LevelReader reader&&!reader.hasChunksAt(
                BlockPos.containing(Math.min(x,x+c*length)-BODY,fromY,Math.min(z,z+s*length)-BODY),
                BlockPos.containing(Math.max(x,x+c*length)+BODY,fromY,Math.max(z,z+s*length)+BODY))) return false;
        int n=Math.max(1,(int)Math.ceil(length/SAMPLE-1e-9));
        for(int k=1;k<=n;k++) {
            double d=length*k/n,px=x+c*d,pz=z+s*d,bed=bedUnder(level,px,fromY,pz);
            if(Double.isNaN(bed)||!level.getFluidState(BlockPos.containing(px,bed+.1,pz)).is(FluidTags.WATER)) return false;
            lo=Math.min(lo,bed);hi=Math.max(hi,bed);
            if(hi-lo>STEP+1e-6) return false;
            double top=Math.max(lastBed,bed)+.01;
            var swept=new AABB(Math.min(lastX,px)-BODY,top,Math.min(lastZ,pz)-BODY,Math.max(lastX,px)+BODY,top+HEIGHT-.01,Math.max(lastZ,pz)+BODY);
            if(!level.noBlockCollision(null,swept)) return false;
            lastX=px;lastZ=pz;lastBed=bed;
        }
        return true;
    }

    /** Hours: it keeps all of them (no day or night rule on its movement); a pure place for the refuge preference to ask. */
    public static boolean day(long clock) {return !SmallFaunaStock.Rules.night(clock);}
}
