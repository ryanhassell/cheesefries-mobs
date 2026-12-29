package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** SMALL FAUNA 2.26 (SF2-32), A5 and A7. THE FLAMINGO'S RULES, pure: where it wades, when it rests, when a flock marches, how far it runs
 *  before it flies. {@link Flamingo} only applies them, so every number here is tested on a fake shore without a world.
 *
 *  <ul>
 *  <li><b>Wading</b>: it stands in water 0.2 to 1.5 deep ({@link #wadeCell}: whole blocks of water over a solid bed, one block of it, with
 *      room for a 1.5-tall body). A wading target is a CELL chosen by {@link Spots#choose} (a scan of up to 8, a soft pick, a claim of
 *      capacity one) and reached at a jittered point of it, never the block centre (A7).</li>
 *  <li><b>Resting</b>: at night always, by day 400 to 1600 ticks now and then, on one leg with the head tucked on the back.</li>
 *  <li><b>The march</b> (its courtship display, A5): only in the breeding season and only with {@link #MARCH_ADULTS} or more adults within 16.
 *      Which epoch of 600 ticks has a march, when in it, how long (100 to 200 ticks) and which way is a function of the flock's leader's id
 *      and the clock alone ({@link #march}), so every member that sees the same leader agrees without talking.</li>
 *  <li><b>The flush</b>: a person within 12 (6 sneaking) sends it on a run-up of 8 to 12 blocks across the water, then a low flight of 30
 *      to 60 blocks that lands back on water.</li></ul> */
public final class FlamingoRules {
    private FlamingoRules() {}

    /** 2.26: water 0.2 to 1.5 deep. */
    public static final double WADE_LEAST=.2,WADE_MOST=1.5;
    /** The reach of a wading search (blocks) and of the feed (head down within this of the swarm). */
    public static final int WADE_RADIUS=8;
    public static final double FEED_REACH=1.5;
    /** The wading claim kind (a standing place in the shallows: one flamingo). */
    public static final byte WADE_KIND=(byte)'F';
    public static final int WADE_CAPACITY=1;
    /** A feed takes a swarm's shrimp once per 200 ticks; a sweep with the bill takes 44 ticks. */
    public static final int FEED_EVERY=200,SWEEP_TICKS=44;
    /** A cosmetic sweep (no swarm in reach) lasts 80 to 200 ticks and comes every 300 to 800. */
    public static final int BOUT_LEAST=80,BOUT_MOST=200,BOUT_EVERY_LEAST=300,BOUT_EVERY_MOST=800;
    /** A rest by day lasts 400 to 1600 ticks. */
    public static final int REST_LEAST=400,REST_MOST=1600;
    /** A march needs this many adults within {@link #MARCH_REACH}, lasts 100 to 200 ticks and may begin once per {@link #MARCH_EPOCH}. */
    public static final int MARCH_ADULTS=6,MARCH_LEAST=100,MARCH_MOST=200,MARCH_EPOCH=600;
    public static final double MARCH_REACH=16,MARCH_SPACING=1.0,MARCH_PACK=3;
    /** The flush: a person within 12 (6 sneaking), a run-up of 8 to 12 blocks, a flight of 30 to 60. */
    public static final double FLUSH=12,RUN_LEAST=8,RUN_MOST=12,FLY_LEAST=30,FLY_MOST=60;
    /** A run-up not finished in this many ticks ends in the air anyway. */
    public static final int RUN_TICKS=80;

    // ---------------------------------------------------------------- the shore

    /** What the rules read of the world. */
    public interface Shore {
        boolean water(BlockPos pos);
        boolean solid(BlockPos pos);
        /** No block in the body's way (air, or water). */
        boolean free(BlockPos pos);
    }

    /** Whole blocks of water over {@code cell} counting the cell itself (at most 4). */
    public static double depth(Shore shore,BlockPos cell) {
        int n=0;
        for(int i=0;i<4;i++) {if(!shore.water(cell.above(i))) break;n++;}
        return n;
    }
    /** Whether {@code cell} is a standing place in the shallows: water, a solid bed under it, the depth in 0.2 to 1.5, and room over the
     *  head (the body is 1.5 tall: the cell above the water and the one over it are free). */
    public static boolean wadeCell(Shore shore,BlockPos cell) {
        if(!shore.water(cell)||!shore.solid(cell.below())) return false;
        double depth=depth(shore,cell);
        if(depth<WADE_LEAST||depth>WADE_MOST) return false;
        var top=cell.above((int)depth);
        // Waterlogged roots can block the foot cell even with clear air overhead.
        return shore.free(cell)&&shore.free(top)&&shore.free(top.above());
    }
    /** A dry cell beside the shallows (within 2) where it may stand: solid under it, free over it. */
    public static boolean shoreCell(Shore shore,BlockPos cell) {
        if(shore.water(cell)||!shore.solid(cell.below())||!shore.free(cell)||!shore.free(cell.above())) return false;
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) if(wadeCell(shore,cell.offset(dx,0,dz))) return true;
        return false;
    }
    /** A cell to wade to: a claimed wading cell within {@link #WADE_RADIUS} of {@code from}, a soft pick that prefers cells a few blocks away
     *  (it wades about, it does not shuffle), claimed so that no two flamingos take one cell. Null when the shallows are full or absent. */
    public static BlockPos chooseWade(Spots.Env env,Shore shore,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,long now) {
        return Spots.choose(env,claims,WADE_KIND,WADE_CAPACITY,who,from,WADE_RADIUS,2,random,c->wadeCell(shore,c),
                c->-Math.abs(Math.sqrt(horizontalSq(from,c))-3.5),2.5,now);
    }
    /** Where the bird stands to feed from a swarm over {@code swarmAt}: the swarm's own column if it can wade there, else the best wading cell
     *  within 2. Null when there is none (a swarm in deep water is left alone). */
    public static BlockPos feedCell(Spots.Env env,Shore shore,BlockPos swarmAt,RandomSource random) {
        for(int dy=0;dy>=-4;dy--) {
            var c=swarmAt.offset(0,dy,0);
            if(wadeCell(shore,c)) return c;
            if(shore.solid(c)) break;
        }
        var near=Spots.scan(env,swarmAt,2,3,random,c->wadeCell(shore,c),4);
        return near.isEmpty()?null:near.get(0);
    }
    public static double horizontalSq(BlockPos a,BlockPos b) {
        double dx=a.getX()-b.getX(),dz=a.getZ()-b.getZ();
        return dx*dx+dz*dz;
    }

    // ---------------------------------------------------------------- the day

    /** Night, from the world clock: the flock rests through it. */
    public static boolean night(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t>=13000&&t<23000;
    }
    /** How many ticks a daytime rest lasts. */
    public static int restTicks(RandomSource random) {return REST_LEAST+random.nextInt(REST_MOST-REST_LEAST+1);}
    /** Whether a rest begins now: always at night, by day one look in six (the caller looks every 40 ticks) when nobody is near. */
    public static boolean restNow(boolean night,int dayRoll,boolean personNear) {
        if(night) return true;
        return !personNear&&dayRoll==0;
    }
    /** Ticks to the next cosmetic sweep. */
    public static int boutWait(RandomSource random) {return BOUT_EVERY_LEAST+random.nextInt(BOUT_EVERY_MOST-BOUT_EVERY_LEAST+1);}
    public static int boutTicks(RandomSource random) {return BOUT_LEAST+random.nextInt(BOUT_MOST-BOUT_LEAST+1);}

    // ---------------------------------------------------------------- the march

    /** The display needs the breeding season and a flock of six. */
    public static boolean displays(int adultsNear,float breeding) {
        return adultsNear>=MARCH_ADULTS&&breeding>Courtship.BREEDING_FROM;
    }
    /** A march: whether it is on, the heading (radians, the direction of travel on the xz plane) and the ticks left. */
    public record March(boolean on,double heading,int left) {}
    /** Pure in (leader id, tick): one epoch in four has a march, which begins up to 200 ticks into the epoch and lasts 100 to 200. */
    public static March march(UUID leader,long gameTime) {
        long epoch=Math.floorDiv(gameTime,(long)MARCH_EPOCH);
        long h=mix(leader.getLeastSignificantBits()^(epoch*0x9E3779B97F4A7C15L));
        double heading=((h>>>24)&0xFFFF)/65535.0*Math.PI*2;
        if((h&3)!=0) return new March(false,heading,0);
        int start=(int)Math.floorMod(h>>>8,200L);
        int length=MARCH_LEAST+(int)Math.floorMod(h>>>40,(long)(MARCH_MOST-MARCH_LEAST+1));
        int t=(int)Math.floorMod(gameTime,(long)MARCH_EPOCH);
        if(t<start||t>=start+length) return new March(false,heading,0);
        return new March(true,heading,start+length-t);
    }
    /** A follower's place in a marching pack: a slot round the leader, a tight spacing (a pack within 3). */
    public static Vec3 marchSlot(UUID self,Vec3 leader,List<org.realisticworldgen.fabric.bird.LooseFlock.Member> kin,long gameTime) {
        return org.realisticworldgen.fabric.bird.LooseFlock.slot(self,leader,kin,MARCH_SPACING,gameTime);
    }

    // ---------------------------------------------------------------- the flush

    /** How far the run-up goes, 8 to 12, for a roll in [0,1). */
    public static double runLength(double roll) {return RUN_LEAST+Math.max(0,Math.min(.999999,roll))*(RUN_MOST-RUN_LEAST);}
    /** How far the flight goes, 30 to 60, for a roll in [0,1). */
    public static double flightLength(double roll) {return FLY_LEAST+Math.max(0,Math.min(.999999,roll))*(FLY_MOST-FLY_LEAST);}

    static boolean disturbed(double distanceSqr,boolean sneaking,double margin) {
        double range=Flush.reach(FLUSH,sneaking)+margin;
        return distanceSqr<=range*range;
    }

    /** Keep the usual flight when the far shore is quiet. If someone is waiting there,
     *  try either side of the same arc before searching for shallow water just once. */
    static BlockPos landingAim(Vec3 start,double away,double jitter,double far,
            Function<BlockPos,BlockPos> loadedSurface,Predicate<BlockPos> quiet) {
        double angle=away+jitter;
        for(double d=far;d>=8;d-=8) {
            var ahead=loadedSurface.apply(column(start,angle,d));
            if(ahead==null)continue;
            if(quiet.test(ahead))return ahead;
            double turn=Math.copySign(Math.PI/4,-jitter);
            var side=loadedSurface.apply(column(start,angle+turn,d));
            if(side!=null&&quiet.test(side))return side;
            var other=loadedSurface.apply(column(start,angle-turn,d));
            if(other!=null&&quiet.test(other))return other;
            // Only an unloaded approach warrants going below the normal flight length.
            if(d-8<FLY_LEAST)break;
        }
        return null;
    }

    private static BlockPos column(Vec3 start,double angle,double distance) {
        return BlockPos.containing(start.x+Math.cos(angle)*distance,start.y,start.z+Math.sin(angle)*distance);
    }
    /** The point of a run-up: {@code length} blocks from {@code at} along the line away from {@code threat} (east when it is on top of it). */
    public static Vec3 runPoint(Vec3 at,Vec3 threat,double length,double jitterRadians) {
        double dx=at.x-(threat==null?at.x-1:threat.x),dz=at.z-(threat==null?at.z:threat.z);
        double a=Math.atan2(dz,dx)+jitterRadians;
        return new Vec3(at.x+Math.cos(a)*length,at.y,at.z+Math.sin(a)*length);
    }

    static long mix(long z) {
        z=(z^(z>>>30))*0xBF58476D1CE4E5B9L;
        z=(z^(z>>>27))*0x94D049BB133111EBL;
        return z^(z>>>31);
    }
}
