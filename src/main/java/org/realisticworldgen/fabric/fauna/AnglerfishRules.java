package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.ArrayList;
import java.util.List;

/** MORE FAUNA MF-B15 (design/more-fauna/anglerfish.md 4 to 6). The anglerfish's numbers and rules, PURE: no level, no entity. The
 *  entity, its goals and its content class call these, and {@code AnglerfishBehaviourTests} pins each one.
 *
 *  <ul>
 *  <li><b>The band.</b> The dark water: {@link #DARK_BELOW} water cells over the fish (where vanilla water has dimmed the sky light
 *      to nothing) and {@link #OFF_BED} cells over the bed (midwater: the floor belongs to the isopod and the hagfish).</li>
 *  <li><b>The tell.</b> A prey held within {@link #TEMPT_RANGE} of the bulb for {@link #TELL} ticks before the gulp: BF-G1's
 *      {@link Tell}, never shorter than its own minimum.</li>
 *  <li><b>Satiety.</b> After a meal, {@link #SATED_MIN} to {@link #SATED_MAX} ticks with no scan and no nudge.</li>
 *  <li><b>The startle.</b> A player (not a spectator) within {@link #STARTLE_RANGE}: the lure goes dark for
 *      {@link #DARK_MIN} to {@link #DARK_MAX} ticks and the fish backs {@link #BACK_MIN} to {@link #BACK_MAX} blocks off. Never for
 *      a fish let out of a bucket.</li>
 *  <li><b>The nudge.</b> At most {@link #NUDGE_MAX_PREY} prey inside the lure box are pushed toward the bulb by {@link #NUDGE}
 *      a tick, never more than {@link #NUDGE_CAP} (a shoal's own shove is .20: this is a current, not a pull).</li>
 *  </ul> */
public final class AnglerfishRules {
    private AnglerfishRules() {}

    // ---------------------------------------------------------------- the band (goal 1)
    /** Water cells that must lie over a fish for it to be in the dark, and over the bed before it is midwater. */
    public static final int DARK_BELOW=15,OFF_BED=3;
    /** Ticks between two reads of the water column. */
    public static final int BAND_EVERY=20;

    // ---------------------------------------------------------------- the lure box (goal 2)
    /** The one scan box round the bulb: 8 by 6 by 8, read every {@link #SCAN_EVERY} ticks, staggered per fish. */
    public static final double BOX_X=8,BOX_Y=6,BOX_Z=8;
    public static final int SCAN_EVERY=20;
    /** A prey this close to the bulb is tempted: the bulb jigs and the jaw sets. */
    public static final double TEMPT_RANGE=1.5;
    /** The wind-up before a gulp, in ticks. BF-G1's {@link Tell#MIN} is the floor. */
    public static final int TELL=Tell.MIN;
    /** The gulp's reach, in blocks past the hitbox. */
    public static final double REACH=.9;

    // ---------------------------------------------------------------- the startle
    public static final double STARTLE_RANGE=4;
    public static final int DARK_MIN=60,DARK_MAX=120;
    public static final double BACK_MIN=2,BACK_MAX=3;

    // ---------------------------------------------------------------- the nudge
    public static final int NUDGE_MAX_PREY=3;
    public static final double NUDGE=.012,NUDGE_CAP=.02;
    /** How long a nudge lasts after the box saw the prey: until the next scan. */
    public static final int NUDGE_TICKS=20;

    // ---------------------------------------------------------------- satiety (goal 3)
    /** The rest after a meal, a quarter to half a day. */
    public static final int SATED_MIN=6000,SATED_MAX=12000;
    /** The rest after a lunge that took nothing: a miss is not a meal. */
    public static final int MISS_MIN=200,MISS_MAX=400;

    // ---------------------------------------------------------------- the drift (goal 4)
    /** Ticks without prey before a new post is looked for. */
    public static final int IDLE_MIN=600,IDLE_MAX=1200;
    /** The new post is this far off, inside the band. */
    public static final double POST_MIN=4,POST_MAX=10;
    /** A third of the herring's cruise, in blocks a tick (the herring's is about .1). */
    public static final double DRIFT_SPEED=.035;
    /** A fish let out of a bucket stays this near where it was let go. */
    public static final double BUCKET_LEASH=3;

    // ---------------------------------------------------------------- the band

    /** Whether a cell with this much water above it is dark, pure: the sky light is gone from {@link #DARK_BELOW} cells down. */
    public static boolean dark(int waterAbove) {return waterAbove>=DARK_BELOW;}
    /** Whether a cell is in the band: dark, and at least {@link #OFF_BED} water cells over the bed. */
    public static boolean inBand(int waterAbove,int waterBelow) {return dark(waterAbove)&&waterBelow>=OFF_BED;}
    /** The highest y a fish may hang at: {@link #DARK_BELOW} under the water's top. */
    public static double bandTop(double surfaceTop) {return surfaceTop-DARK_BELOW;}
    /** The lowest y a fish may hang at: {@link #OFF_BED} over the bed's top. */
    public static double bandBottom(double bedTop) {return bedTop+OFF_BED;}
    /** Whether the column holds a band at all (it needs room for both). */
    public static boolean hasBand(double surfaceTop,double bedTop) {return bandTop(surfaceTop)>=bandBottom(bedTop);}
    /** Whether a fish at {@code y} is outside its band (false when the column holds none: nothing to steer to). */
    public static boolean needsCorrection(double y,double surfaceTop,double bedTop) {
        return hasBand(surfaceTop,bedTop)&&(y>bandTop(surfaceTop)||y<bandBottom(bedTop));
    }
    /** {@code y} clamped into the band (the bed's floor wins if the band is empty). */
    public static double clampToBand(double y,double surfaceTop,double bedTop) {
        double top=bandTop(surfaceTop),bottom=bandBottom(bedTop);
        if(top<bottom) return Math.max(y,bottom);
        return Math.max(bottom,Math.min(top,y));
    }

    // ---------------------------------------------------------------- the lure box

    /** The one scan box: 8 by 6 by 8 round the bulb. */
    public static AABB lureBox(Vec3 bulb) {return new AABB(bulb,bulb).inflate(BOX_X/2,BOX_Y/2,BOX_Z/2);}
    /** Whether a prey at this distance from the bulb is tempted. */
    public static boolean tempted(double distanceToBulb) {return distanceToBulb<=TEMPT_RANGE;}

    // ---------------------------------------------------------------- the tell

    /** Whether a prey held in the tempt state for {@code heldTicks} ticks may be gulped: {@link #TELL} or more. */
    public static boolean tellDone(int heldTicks) {return heldTicks>=TELL;}

    // ---------------------------------------------------------------- satiety

    /** The satiety a meal gives, in [{@link #SATED_MIN},{@link #SATED_MAX}]. */
    public static int satedFor(RandomSource random) {return range(random,SATED_MIN,SATED_MAX);}
    /** The rest after a miss. */
    public static int missFor(RandomSource random) {return range(random,MISS_MIN,MISS_MAX);}
    /** Whether the fish is sated at the level clock {@code now}, its meal having set {@code satedUntil}. */
    public static boolean sated(long now,long satedUntil) {return now<satedUntil;}
    /** Whether the box may be scanned for prey (and prey nudged): not while sated. The startle still reads players. */
    public static boolean mayHunt(long now,long satedUntil) {return !sated(now,satedUntil);}

    // ---------------------------------------------------------------- the startle

    /** Whether this entity startles the fish: a player, not a spectator, within {@link #STARTLE_RANGE}; and the fish is wild
     *  (a fish let out of a bucket hangs in its tank and glows). */
    public static boolean startles(boolean player,boolean spectator,double distance,boolean fromBucket) {
        return !fromBucket&&player&&!spectator&&distance<=STARTLE_RANGE;
    }
    public static int darkFor(RandomSource random) {return range(random,DARK_MIN,DARK_MAX);}
    public static double backOff(RandomSource random) {return BACK_MIN+random.nextDouble()*(BACK_MAX-BACK_MIN);}

    // ---------------------------------------------------------------- the nudge

    /** The nudge for one prey: toward the bulb by {@link #NUDGE} a tick, never over {@link #NUDGE_CAP}; zero on the bulb. */
    public static Vec3 nudge(Vec3 prey,Vec3 bulb) {
        Vec3 way=bulb.subtract(prey);
        double length=way.length();
        if(length<1e-6) return Vec3.ZERO;
        return way.scale(Math.min(NUDGE,NUDGE_CAP)/length);
    }
    /** Which prey are nudged: the nearest {@link #NUDGE_MAX_PREY} of those whose position lies inside the lure box, nearest first.
     *  {@code positions} are prey positions in the order the box returned them; the result holds their indexes. */
    public static List<Integer> nudged(Vec3 bulb,List<Vec3> positions) {
        var box=lureBox(bulb);
        var inside=new ArrayList<Integer>();
        for(int i=0;i<positions.size();i++) if(box.contains(positions.get(i))) inside.add(i);
        inside.sort((a,b)->Double.compare(positions.get(a).distanceToSqr(bulb),positions.get(b).distanceToSqr(bulb)));
        return inside.size()<=NUDGE_MAX_PREY?inside:new ArrayList<>(inside.subList(0,NUDGE_MAX_PREY));
    }

    // ---------------------------------------------------------------- the drift

    public static int idleFor(RandomSource random) {return range(random,IDLE_MIN,IDLE_MAX);}
    /** Whether a new post is due: while sated, once per meal ({@code mealPending}: the fish has not yet moved for this meal);
     *  otherwise when {@code idle} ticks have passed since the last prey or post. */
    public static boolean driftDue(boolean sated,boolean mealPending,long now,long lastPrey,long idle) {
        return sated?mealPending:now-lastPrey>=idle;
    }

    private static int range(RandomSource random,int min,int max) {return max<=min?min:min+random.nextInt(max-min+1);}
}
