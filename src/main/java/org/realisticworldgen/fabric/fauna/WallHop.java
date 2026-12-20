package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.UUID;

/** SF2-17 (2.12, A5, A7). THE CANYON WREN'S WALL WORK, pure: hops of half a block to a block across a vertical rock face with the
 *  body held against it, and the probes of its bill into a crack. {@link PerchBird} lands a bird on a wall and holds it there; this is
 *  what it does once it is there.
 *
 *  <ul>
 *  <li>A HOP ({@link #choose}): the candidates are the (up to nine) rock blocks at and round the one it clings to whose open face
 *      is the same face (nothing in front of them, so a body fits), each with a point on the face that is
 *      {@link #HOP_LEAST} to {@link #HOP_MOST} blocks from where it is and never the cell's middle. {@link Spots#pick} chooses
 *      among them (a soft score, a cell somebody else holds is skipped, a crowded one is less liked) and the block is CLAIMED
 *      ({@link PerchFinder#CLAIM}, capacity 1, the claim a perch takes), so eight wrens on one patch of wall go to eight different
 *      blocks, not the nearest.</li>
 *  <li>The flight of one hop ({@link #along}) is a short ease along the plane of the face with a bump of at most {@link #BUMP}
 *      OUT from it: it never goes into the rock and never farther than {@link #OFF} + {@link #BUMP} from the face, which is the
 *      "stays on the wall face" rule.</li>
 *  <li>A PROBE ({@link #probeIn}, {@link #spray}): every {@link #PROBE_LEAST} to {@link #PROBE_MOST} ticks the bill goes into a
 *      crack and {@link #SPRAY} block particles of the face come out. It reads a block's state for the particle and writes nothing.</li></ul>
 *  Nothing here changes a block, and no target is a block's middle (BirdTargetLintTests covers the sources). */
public final class WallHop {
    private WallHop() {}

    /** A hop is this long on the face (blocks), 5 to 8 ticks, in bouts of 2 to 5 hops 8 to 24 ticks apart, with a rest between bouts. */
    public static final double HOP_LEAST=.5,HOP_MOST=1.0;
    public static final int HOP_TICKS_LEAST=5,HOP_TICKS_MOST=8,PAUSE_LEAST=8,PAUSE_MOST=24,BOUT_LEAST=2,BOUT_MOST=5,REST_LEAST=100,REST_MOST=280;
    /** The bill goes into a crack every 40 to 120 ticks; it stays in for this many ticks; the face gives off this many block particles. */
    public static final int PROBE_LEAST=40,PROBE_MOST=120,PROBE_TICKS=10,SPRAY=4;
    /** How far OUT from the rock a hop's arc may bulge, and how far from the face the body sits at rest ({@link PerchFinder#WALL_OFF}). */
    public static final double BUMP=.08,OFF=PerchFinder.WALL_OFF;
    /** The part of a block's face a hop may land on (about its middle, so the body is never on an edge) and the tries for a point. */
    public static final double INSET=.28;
    public static final int POINT_TRIES=12;
    /** The claim a wall block takes: the perch claim, so a wren hopping onto a block and a wren landing on it ask the same question. */
    public static final byte CLAIM=PerchFinder.CLAIM;

    /** The world as a hop reads it. */
    public interface Wall {
        /** Rock a bird can cling to. */
        boolean rock(BlockPos pos);
        /** Nothing solid and no fluid: a body fits. */
        boolean open(BlockPos pos);
    }

    /** One chosen hop: the block clung to, the exact point on its face (the body's middle) and the ticks the hop takes. */
    public record Hop(BlockPos support,Vec3 point,int ticks) {}
    /** The block particles of a probe: the block whose state they show, where they come out and how many. */
    public record Spray(BlockPos block,Vec3 at,int count) {}

    // ---------------------------------------------------------------- where it is

    /** The rock block a body at {@code at} clings to on the face that looks {@code face}. */
    public static BlockPos supportOf(Vec3 at,Direction face) {
        return BlockPos.containing(at.x-face.getStepX()*(.5+OFF),at.y,at.z-face.getStepZ()*(.5+OFF));
    }
    /** How far the point stands off the rock's face (a hair under {@link #OFF} is inside the rock). */
    public static double standOff(Vec3 point,BlockPos support,Direction face) {
        return (point.x-(support.getX()+.5))*face.getStepX()+(point.z-(support.getZ()+.5))*face.getStepZ()-.5;
    }
    /** A point on the face of {@code support}, {@code along} blocks to the side (clockwise) and {@code up} from its middle. */
    public static Vec3 pointOn(BlockPos support,Direction face,double along,double up) {
        var side=face.getClockWise();
        double off=.5+OFF;
        return new Vec3(support.getX()+.5+face.getStepX()*off+side.getStepX()*along,support.getY()+.5+up,
                support.getZ()+.5+face.getStepZ()*off+side.getStepZ()*along);
    }

    // ---------------------------------------------------------------- the hop

    /** The next hop of a wren clinging at {@code at}, or null when no free block with a point in range is round it. The block is
     *  claimed for {@code who}; the caller releases the one it leaves. */
    public static Hop choose(Wall wall,Spots.Claims claims,UUID who,Vec3 at,Direction face,RandomSource random,long now) {
        var here=supportOf(at,face);
        var side=face.getClockWise();
        var cells=new ArrayList<BlockPos>(8);
        var points=new java.util.HashMap<BlockPos,Vec3>();
        for(int du=-1;du<=1;du++) for(int dv=-1;dv<=1;dv++) {
            var cell=here.relative(side,du).above(dv);
            var front=cell.relative(face);
            if(!wall.rock(cell)||!wall.open(front)||!wall.open(front.above())) continue;
            var p=pointInRange(cell,face,at,random);
            if(p==null) continue;
            cells.add(cell);points.put(cell,p);
        }
        for(int attempt=0;attempt<3&&!cells.isEmpty();attempt++) {
            // a soft pick: a little taste for going up (it creeps up a wall), a crowded block less liked
            var got=Spots.pick(random,cells,c->.25*(c.getY()-here.getY())-PerchFinder.CROWD*claims.holders(c,CLAIM,who,now),
                    PerchFinder.TEMP,c->claims.free(c,CLAIM,who,1,now));
            if(got==null) return null;
            if(claims.claim(got,CLAIM,who,1,now)) {
                return new Hop(got,points.get(got),HOP_TICKS_LEAST+random.nextInt(HOP_TICKS_MOST-HOP_TICKS_LEAST+1));
            }
            cells=new ArrayList<>(cells);cells.remove(got);
        }
        return null;
    }

    /** A point on the face of {@code cell} that is {@link #HOP_LEAST} to {@link #HOP_MOST} from {@code from} and never the middle
     *  of the block; null when the block has none in reach. */
    static Vec3 pointInRange(BlockPos cell,Direction face,Vec3 from,RandomSource random) {
        for(int i=0;i<POINT_TRIES;i++) {
            double along=(random.nextDouble()*2-1)*INSET,up=(random.nextDouble()*2-1)*INSET;
            if(Math.abs(along)<.05&&Math.abs(up)<.05) continue;
            var p=pointOn(cell,face,along,up);
            double d=p.distanceTo(from);
            if(d>=HOP_LEAST&&d<=HOP_MOST) return p;
        }
        return null;
    }

    /** The body's middle {@code t} (0 to 1) of the way through a hop: an ease along the plane of the face, bulging out by up to
     *  {@link #BUMP} in the middle of the hop and never nearer the rock than at rest. */
    public static Vec3 along(Vec3 from,Vec3 to,Direction face,float t) {
        float k=Math.clamp(t,0F,1F);
        double eased=k*k*(3-2*k);
        double bump=Math.sin(Math.PI*k)*BUMP;
        return new Vec3(Mth.lerp(eased,from.x,to.x)+face.getStepX()*bump,Mth.lerp(eased,from.y,to.y),Mth.lerp(eased,from.z,to.z)+face.getStepZ()*bump);
    }

    /** The pause before the next hop of a bout, and the rest after one. */
    public static int pause(RandomSource random) {return PAUSE_LEAST+random.nextInt(PAUSE_MOST-PAUSE_LEAST+1);}
    public static int bout(RandomSource random) {return BOUT_LEAST+random.nextInt(BOUT_MOST-BOUT_LEAST+1);}
    public static int rest(RandomSource random) {return REST_LEAST+random.nextInt(REST_MOST-REST_LEAST+1);}

    // ---------------------------------------------------------------- the probe

    /** Ticks to the next probe: 40 to 120. */
    public static int probeIn(RandomSource random) {return PROBE_LEAST+random.nextInt(PROBE_MOST-PROBE_LEAST+1);}
    /** The particles of a probe by a body at {@code at}: on the face a hair out from the rock, showing the state of the block clung to. */
    public static Spray spray(Vec3 at,Direction face) {
        var block=supportOf(at,face);
        return new Spray(block,new Vec3(at.x-face.getStepX()*(OFF-.03),at.y,at.z-face.getStepZ()*(OFF-.03)),SPRAY);
    }
    /** How far the bill is in the crack through a probe of {@link #PROBE_TICKS}: in over the first third, held, out over the last third. */
    public static float billAt(int into) {
        if(into<0||into>=PROBE_TICKS) return 0F;
        float third=PROBE_TICKS/3F;
        return into<third?into/third:into>PROBE_TICKS-third?(PROBE_TICKS-into)/third:1F;
    }
}
