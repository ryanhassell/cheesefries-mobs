package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** SMALL FAUNA 2.27 (SF2-33). The desert pupfish's rules, pure: when the breeding dress shows, what water it lives in, where a male
 *  holds his spot (and why two males never hold the same one), when a hold turns into a dart, when it picks at the bed, how it
 *  stays near the bed. {@link Pupfish} only carries them out, so each rule here is a unit test that FAILS when the rule breaks. */
public final class PupfishRules {
    private PupfishRules() {}

    /** 2.1: a hitbox of .25 by .15 (5 texels, .35 of a cod). */
    public static final float WIDTH=.3F,HEIGHT=.3F;
    public static final double MAX_HEALTH=3;

    /** The two skins of a {@code SkinStates} pair (2.27): the dull olive-barred coat and the breeding male's iridescent blue. */
    public enum Skin {DULL,BLUE}

    // ---------------------------------------------------------------- the water it lives in

    /** 2.27: "water 0.5-2 deep". */
    public static final double DEPTH_MIN=.5,DEPTH_MAX=2;
    /** It swims this far over the bed's top, on its own height, and a tick's vertical pull never exceeds {@link #PULL_MAX}. */
    public static final double HOVER=.12,DEADBAND=.1,PULL_GAIN=.2,PULL_MAX=.03;

    /** Whether a column of water this deep is a pupfish's. */
    public static boolean depthOk(double depth) {return depth>=DEPTH_MIN&&depth<=DEPTH_MAX;}

    /** Whether a fish in water {@code depthHere} deep may swim on to a column {@code depthThere} deep: into water it likes, or, when
     *  it is somewhere it does not belong (a deep pool, an egg or a command put it there), towards shallower water. */
    public static boolean wants(double depthHere,double depthThere) {
        return depthOk(depthThere)||(!depthOk(depthHere)&&depthThere<depthHere);
    }

    /** The depth of the water standing on a bed whose top is at {@code bedTop}, at (x, z): whole cells while the water goes on, the
     *  last cell by its own fluid height. 0 with no water on it. */
    public static double waterDepth(BlockGetter level,double x,double bedTop,double z) {
        var cell=BlockPos.containing(x,bedTop+.05,z).mutable();
        var fluid=level.getFluidState(cell);
        if(!fluid.is(FluidTags.WATER)) return 0;
        for(int i=0;i<8;i++) {
            var above=level.getFluidState(cell.above());
            if(!above.is(FluidTags.WATER)) return (double)i+fluid.getHeight(level,cell);
            cell.move(0,1,0);
            fluid=above;
        }
        return 8;
    }

    /** The top of the bed under (x, z) as the fish reads it, or NaN (the sculpin's own bed read, one rule for every bed animal). */
    public static double bed(BlockGetter level,double x,double fromY,double z) {return SculpinRules.bedTop(level,x,fromY,z);}

    /** The vertical nudge of a tick that keeps a fish at {@code y} {@link #HOVER} over a bed whose top is {@code bed}: none inside the dead
     *  band, none with no bed (NaN). */
    public static double pull(double y,double bed) {
        if(Double.isNaN(bed)) return 0;
        double d=bed+HOVER-y;
        if(Math.abs(d)<=DEADBAND) return 0;
        return Math.max(-PULL_MAX,Math.min(PULL_MAX,d*PULL_GAIN));
    }

    // ---------------------------------------------------------------- the warm season and the breeding dress

    /** The week temperature from which the males hold spots: "tWeek >= 18 or noWinter" (a tropical or aseasonal place has no cold
     *  season at all). A NaN week is not warm. */
    public static final double WARM_WEEK=18;
    public static boolean breeding(double tWeek,boolean noWinter) {return noWinter||tWeek>=WARM_WEEK;}

    /** The skin: BLUE only for a territorial male in the warm season; every female, every male without a spot and every fish in the cold
     *  season wears the dull coat. */
    public static Skin dress(boolean male,boolean territorial,boolean breeding) {
        return male&&territorial&&breeding?Skin.BLUE:Skin.DULL;
    }

    // ---------------------------------------------------------------- the spot

    /** A spot is a 1.5-block patch over the bed (radius .75); two males' spots are never nearer than 3 blocks (centre to centre). */
    public static final double SPOT_RADIUS=.75,SPOT_SPACING=3,SPOT_REACH=6;
    /** Columns tried for a spot per look, one look every {@link #SCAN_EVERY} ticks while a breeding male has none. */
    public static final int SPOT_TRIES=24,SCAN_EVERY=40;
    /** A hold lasts this long, then the male may pick a new spot (a place's males shift through the season). */
    public static final int HOLD_MIN=2400,HOLD_MAX=6000;
    public static int holdTicks(RandomSource random) {return HOLD_MIN+random.nextInt(HOLD_MAX-HOLD_MIN+1);}

    /** Whether a spot at (ax, az) is spoken for by one held at (bx, bz): nearer than {@link #SPOT_SPACING}. */
    public static boolean crowds(double ax,double az,double bx,double bz) {
        double dx=ax-bx,dz=az-bz;
        return dx*dx+dz*dz<SPOT_SPACING*SPOT_SPACING;
    }

    /** One candidate spot: its column and the bed's top there. */
    public record Spot(double x,double z,double bed) {}

    static boolean spokenFor(Spot candidate,List<Spot> occupied) {
        for(var other:occupied) if(crowds(candidate.x,candidate.z,other.x,other.z)) return true;
        return false;
    }

    /** Bed height in a suitable column, or NaN. Only block coordinates
     *  affect the bed and depth checks at a fixed swim height. */
    @FunctionalInterface interface Bed {double at(int x,int z);}

    static Spot findSpot(double cx,double cz,RandomSource random,Bed suitable,Supplier<List<Spot>> nearby) {
        var list=new ArrayList<Spot>();
        for(int i=0;i<SPOT_TRIES;i++) {
            double a=random.nextDouble()*Math.PI*2,r=Math.sqrt(random.nextDouble())*SPOT_REACH;
            double x=cx+Math.cos(a)*r,z=cz+Math.sin(a)*r;
            int bx=(int)Math.floor(x),bz=(int)Math.floor(z);
            double bed=suitable.at(bx,bz);
            if(Double.isNaN(bed)) continue;
            // Keep the fractional centre for the rim, three-block spacing and random tie-breaks.
            boolean patch=true;
            for(int k=0;k<4&&patch;k++) {
                double rx=x+(k<2?(k==0?1:-1):0)*SPOT_RADIUS,rz=z+(k>=2?(k==2?1:-1):0)*SPOT_RADIUS;
                int px=(int)Math.floor(rx),pz=(int)Math.floor(rz);
                if(px!=bx||pz!=bz) patch=!Double.isNaN(suitable.at(px,pz));
            }
            if(patch) list.add(new Spot(x,z,bed));
        }
        if(list.isEmpty()) return null;
        // Every candidate shares the same fish-centred search box. Discard this list after the pick.
        var occupied=nearby.get();
        return pickSpot(list,s->spokenFor(s,occupied),cx,cz,random);
    }

    /** Where a male takes his spot: of the free candidates (water that is {@link #depthOk}, within {@link #SPOT_REACH}), the one with
     *  the lowest distance plus a jitter of up to two blocks, so the males of one pool spread over it and are never all sent to the
     *  nearest cell. {@code taken} says a candidate is another male's. Null when none is free. */
    public static Spot pickSpot(List<Spot> candidates,Predicate<Spot> taken,double x,double z,RandomSource random) {
        Spot best=null;double bestScore=Double.MAX_VALUE;
        for(var spot:candidates) {
            double d=Math.hypot(spot.x()-x,spot.z()-z);
            if(d>SPOT_REACH||taken.test(spot)) continue;
            double score=d+random.nextDouble()*2;
            if(score<bestScore) {bestScore=score;best=spot;}
        }
        return best;
    }

    /** A point of the patrol inside a spot: a random bearing at up to the spot's radius. */
    public static double[] patrolPoint(double spotX,double spotZ,RandomSource random) {
        double a=random.nextDouble()*Math.PI*2,r=Math.sqrt(random.nextDouble())*SPOT_RADIUS;
        return new double[]{spotX+Math.cos(a)*r,spotZ+Math.sin(a)*r};
    }

    // ---------------------------------------------------------------- the dart

    /** A territorial male darts at another male within 2 blocks: a chase of 10 to 20 ticks, no harm, then a rest before the next. */
    public static final double DART_RANGE=2;
    public static final int DART_MIN=10,DART_MAX=20,DART_REST_MIN=60,DART_REST_MAX=120;
    public static int dartTicks(RandomSource random) {return DART_MIN+random.nextInt(DART_MAX-DART_MIN+1);}
    public static int dartRest(RandomSource random) {return DART_REST_MIN+random.nextInt(DART_REST_MAX-DART_REST_MIN+1);}
    /** The whole rule: a male holding a spot in the warm season, another MALE within the range, and the rest over. A female is never darted
     *  at, a dull male outside the season is left alone, and a fish with no spot defends nothing. */
    public static boolean mayDart(boolean male,boolean territorial,boolean breeding,boolean rivalMale,double distance,int restLeft) {
        return male&&territorial&&breeding&&rivalMale&&distance<=DART_RANGE&&restLeft<=0;
    }
    /** The push a rival takes when the dart reaches him: away, never damage. Blocks a tick. */
    public static final double SHOVE=.1;

    // ---------------------------------------------------------------- the pick

    /** PICK at the bed every 20 to 60 ticks (cosmetic, no block): a nod of {@link #PICK_LEN} ticks. */
    public static final int PICK_MIN=20,PICK_MAX=60,PICK_LEN=8;
    /** The nose can reach the bed only this far over it. */
    public static final double PICK_BAND=.35;
    public static int pickTicks(RandomSource random) {return PICK_MIN+random.nextInt(PICK_MAX-PICK_MIN+1);}
    /** Whether a pick may happen now: in water, over the bed within {@link #PICK_BAND}, and not darting or fleeing. */
    public static boolean mayPick(boolean inWater,double y,double bed,boolean darting,boolean fleeing) {
        return inWater&&!darting&&!fleeing&&!Double.isNaN(bed)&&y-bed<=PICK_BAND;
    }

    // ---------------------------------------------------------------- the swim

    /** The roam: a target within this many blocks, a look at most every {@link #ROAM_GIVE_UP} ticks. */
    public static final double ROAM_REACH=4;
    public static final int ROAM_GIVE_UP=60;
    /** A scatter from a heron: ticks and blocks a tick. */
    public static final int FLEE_FOR=24;
    public static final double FLEE_SPEED=.1;
}
