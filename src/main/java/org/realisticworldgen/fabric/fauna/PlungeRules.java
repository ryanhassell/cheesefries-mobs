package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** SMALL FAUNA 2.9 (SF2-15). THE KINGFISHER'S FISHING, as pure rules: what it watches, what it will dive for, how a dive runs,
 *  how often it misses, how it picks one fish out of several, how it chooses a perch, and how hungry it is. {@link Kingfisher}
 *  only applies these, so every number here is tested without a world and the entity holds none of its own.
 *
 *  <ul>
 *  <li>WATCH: every {@link #SCAN_EVERY} (20) ticks, in ONE box {@link #BOX_W} x {@link #BOX_H} x {@link #BOX_W} (3 x 4 x 3) below
 *      the perch ({@link #scanBox}), never a radius search over the level.</li>
 *  <li>WHAT: a fish the food web lists for the kingfisher AND that fits its mouth (.3: a minnow, a sculpin; never a trout or a
 *      pupfish), that is in water and no deeper under the surface than {@link #DEPTH_MOST} (1 or 2).</li>
 *  <li>PLUNGE: {@link #DIVE_LEAST} to {@link #DIVE_MOST} (8 to 12) ticks to the splash point; one dive in {@link #MISS_ONE_IN} (3)
 *      takes nothing whatever the fish does, and a fish that moved out of reach takes nothing either ({@link #resolve}).</li>
 *  <li>BEAT: {@link #BEAT_SWINGS} (3) swings of {@link #BEAT_SWING_TICKS} ticks, then the swallow.</li>
 *  <li>BOB: a head-bob every {@link #BOB_LEAST} to {@link #BOB_MOST} (40 to 80) ticks on a perch.</li>
 *  <li>HOVER (no perch in reach): {@link #HOVER_UP_LEAST} to {@link #HOVER_UP_MOST} (2 to 4) blocks above the water for
 *      {@link #HOVER_HOLD_LEAST} to {@link #HOVER_HOLD_MOST} ticks before the plunge.</li>
 *  <li>BURROW: it stays in its burrow {@link #BURROW_LEAST} to {@link #BURROW_MOST} (200 to 600) ticks.</li>
 *  <li>HUNGER: it is a predator that gets full. A meal feeds by the food web's worth of the prey ({@link FoodWeb#worth}); it fishes
 *      only below {@link #HUNGRY_BELOW}; a parent with young to feed fishes whatever its own belly says.</li></ul> */
public final class PlungeRules {
    private PlungeRules() {}

    public static final int SCAN_EVERY=20,BOX_W=3,BOX_H=4;
    /** The depth under the surface a fish may be at (1 is the top layer of water). */
    public static final int DEPTH_LEAST=1,DEPTH_MOST=2;
    public static final int DIVE_LEAST=8,DIVE_MOST=12;
    /** One dive in this many takes nothing. */
    public static final int MISS_ONE_IN=3;
    public static final int BEAT_SWINGS=3,BEAT_SWING_TICKS=12;
    public static final int BOB_LEAST=40,BOB_MOST=80;
    public static final int HOVER_UP_LEAST=2,HOVER_UP_MOST=4,HOVER_HOLD_LEAST=15,HOVER_HOLD_MOST=30;
    /** How often a bird with no perch in reach looks for a hover post. */
    public static final int HOVER_LOOK_EVERY=100;
    public static final int BURROW_LEAST=200,BURROW_MOST=600;
    /** After a stay in the burrow it is out at the mouth this long (it flies in and out). */
    public static final int OUT_LEAST=40,OUT_MOST=90;
    /** A perch is 1 to 4 blocks above the water, with water within a block of the perch's column. */
    public static final int PERCH_LEAST=1,PERCH_MOST=4;
    /** Belly: 1 is full. It falls {@link #DIGEST} a tick (empty in 6000), and it fishes below {@link #HUNGRY_BELOW}. */
    public static final float HUNGRY_BELOW=.6F,DIGEST=1F/6000F;
    /** A dive that ends this close (blocks, level) to the fish's place still reaches it. */
    public static final double REACH=.9;
    /** The claim kind of a fish being dived for (two kingfishers never dive for one fish). */
    public static final byte CLAIM=(byte)'K';

    // ---------------------------------------------------------------- what it watches

    /** The one box a scan looks in: 3 wide, 4 high BELOW the perch's feet, 3 long. */
    public static AABB scanBox(Vec3 feet) {
        return new AABB(feet.x-BOX_W/2.0,feet.y-BOX_H,feet.z-BOX_W/2.0,feet.x+BOX_W/2.0,feet.y,feet.z+BOX_W/2.0);
    }

    /** Whether the fish is shallow enough: 1 or 2 under the surface. */
    public static boolean depthOk(int depthUnderSurface) {return depthUnderSurface>=DEPTH_LEAST&&depthUnderSurface<=DEPTH_MOST;}

    /** THE RULE: a fish it dives for is one the food web lists for it that fits the mouth ({@code .3}), is edible for it, is in
     *  water, and is in the top two layers of it. {@code scale} is the prey's size scale. */
    public static boolean fishable(String hunterId,String preyId,double scale,boolean edible,boolean inWater,int depthUnderSurface) {
        return inWater&&depthOk(depthUnderSurface)
                &&SnapPreyGoal.strictAllows(hunterId,preyId,scale,edible,false);
    }

    // ---------------------------------------------------------------- the choice of one fish (loose, claimed)

    /** Picks ONE fish cell from those in the box: softmax over equal scores (so any of them), cells another kingfisher holds are
     *  skipped, and the pick is CLAIMED so two birds in one tick take two fish. Null when every cell is held or none is given. */
    public static BlockPos pickFish(RandomSource random,List<BlockPos> cells,Spots.Claims claims,UUID who,long now) {
        for(int attempt=0;attempt<3&&!cells.isEmpty();attempt++) {
            var got=Spots.pick(random,cells,c->0,1.0,c->claims.free(c,CLAIM,who,1,now));
            if(got==null) return null;
            if(claims.claim(got,CLAIM,who,1,now)) return got;
            cells=new ArrayList<>(cells);cells.remove(got);
        }
        return null;
    }

    /** A flat env at the water's surface, for the splash point: the jitter is a {@link Spots#jitter} of the fish's cell at this
     *  height, never the cell's centre. */
    public static Spots.Env surface(double surfaceY) {
        return new Spots.Env() {
            @Override public double topY(BlockPos pos) {return surfaceY;}
            @Override public boolean openAt(double x,double y,double z) {return true;}
        };
    }
    /** The splash point above a fish: a jittered point of its cell at the water surface. */
    public static Vec3 splashPoint(BlockPos fishCell,double surfaceY,RandomSource random) {
        return Spots.jitter(surface(surfaceY),fishCell,random,.3,null);
    }

    // ---------------------------------------------------------------- a dive

    public static int diveTicks(RandomSource random) {return DIVE_LEAST+random.nextInt(DIVE_MOST-DIVE_LEAST+1);}
    /** One dive in three takes nothing, fish or no fish. */
    public static boolean misses(RandomSource random) {return random.nextInt(MISS_ONE_IN)==0;}
    /** The end of a dive: it takes the fish only if the fish is still within reach AND the dive was not a miss. */
    public static boolean resolve(boolean fishInReach,boolean missRoll) {return fishInReach&&!missRoll;}
    /** Whether the fish is still where the dive was aimed: level distance to the splash point within {@link #REACH}. */
    public static boolean inReach(Vec3 fish,Vec3 splash) {
        double dx=fish.x-splash.x,dz=fish.z-splash.z;
        return Math.sqrt(dx*dx+dz*dz)<=REACH&&Math.abs(fish.y-splash.y)<=DEPTH_MOST+.5;
    }
    /** The model's {@code plunge} (0..1) at dive tick {@code tick} of {@code dive}: an ease-in (it falls faster as it goes). */
    public static float plungeAt(int tick,int dive) {
        float t=Mth.clamp((float)tick/Math.max(1,dive),0F,1F);
        return t*t;
    }
    /** The velocity for the next dive tick: the rest of the way over the ticks left, so the dive ends ON the splash point. */
    public static Vec3 diveStep(Vec3 at,Vec3 splash,int ticksLeft) {
        return splash.subtract(at).scale(1.0/Math.max(1,ticksLeft));
    }

    // ---------------------------------------------------------------- beating the fish

    /** The model's {@code beat} (0..1): a sawtooth of {@link #BEAT_SWINGS} swings. 0 outside the beating. */
    public static float beatAt(int tick) {
        if(tick<0||tick>=BEAT_SWINGS*BEAT_SWING_TICKS) return 0;
        return (tick%BEAT_SWING_TICKS)/(float)BEAT_SWING_TICKS;
    }
    public static boolean beatOver(int tick) {return tick>=BEAT_SWINGS*BEAT_SWING_TICKS;}

    // ---------------------------------------------------------------- small timers

    public static int bobDelay(RandomSource random) {return BOB_LEAST+random.nextInt(BOB_MOST-BOB_LEAST+1);}
    public static int burrowStay(RandomSource random) {return BURROW_LEAST+random.nextInt(BURROW_MOST-BURROW_LEAST+1);}
    public static int burrowOut(RandomSource random) {return OUT_LEAST+random.nextInt(OUT_MOST-OUT_LEAST+1);}
    public static int hoverUp(RandomSource random) {return HOVER_UP_LEAST+random.nextInt(HOVER_UP_MOST-HOVER_UP_LEAST+1);}
    public static int hoverHold(RandomSource random) {return HOVER_HOLD_LEAST+random.nextInt(HOVER_HOLD_MOST-HOVER_HOLD_LEAST+1);}

    // ---------------------------------------------------------------- the perch

    /** Whether a perch is at a height it fishes from: 1 to 4 above the water. */
    public static boolean perchHeightOk(int heightAboveWater) {return heightAboveWater>=PERCH_LEAST&&heightAboveWater<=PERCH_MOST;}
    /** A species' liking for a perch (added to the finder's score): a perch 1 to 4 over water is liked, 2 or 3 most; one with no
     *  water in reach is disliked (a negative score, not a ban: a bird with nowhere else still sits somewhere). */
    public static double perchScore(int heightAboveWater) {
        if(!perchHeightOk(heightAboveWater)) return -3;
        return heightAboveWater==2||heightAboveWater==3?3.5:2.5;
    }

    // ---------------------------------------------------------------- hunger

    /** Whether it goes fishing: hungry, or a parent with young to feed. */
    public static boolean fishes(float belly,boolean feedingYoung) {return feedingYoung||belly<HUNGRY_BELOW;}
    /** The belly after a meal that feeds {@code worth}. */
    public static float ate(float belly,float worth) {return Math.min(1F,belly+worth);}
    /** The belly one tick later. */
    public static float digest(float belly) {return Math.max(0F,belly-DIGEST);}
}
