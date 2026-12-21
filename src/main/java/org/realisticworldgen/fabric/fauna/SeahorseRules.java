package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/** SMALL FAUNA 2.21 (SF2-27). The seahorse's rules, pure: what it holds, when it holds it, when the pair greets, which place a
 *  place's seahorses are, and where the two dancers are. {@link Seahorse} only carries them out, so every rule here is a unit test
 *  that FAILS when the rule breaks. */
public final class SeahorseRules {
    private SeahorseRules() {}

    /** HOLD (2.21): a plant within this many blocks, looked for every {@link #SCAN_EVERY} ticks. */
    public static final double HOLD_RANGE=4;
    public static final int SCAN_EVERY=40;
    /** A hold lasts this many ticks, least and most. The swim between two holds lasts the interlude below (it swims on longer when no
     *  plant is free: the scan keeps looking). */
    public static final int HOLD_MIN=600,HOLD_MAX=1800;
    public static final int SWIM_MIN=100,SWIM_MAX=400;
    /** A seek that has not arrived by now gives up and swims. */
    public static final int SEEK_MAX=200;
    /** SNICK (2.21): a click of the snout every 40 to 100 ticks. Cosmetic. */
    public static final int SNICK_MIN=40,SNICK_MAX=100;
    /** GREET (2.21): at dawn (day time 0 to 1200) when its pair is within 6, both circle for 200 ticks. */
    public static final long DAWN_FROM=0,DAWN_TO=1200,DAY_LENGTH=24000;
    public static final double GREET_RANGE=6;
    public static final int GREET_TICKS=200;
    /** The circle the two dancers swim round their midpoint (blocks). */
    public static final double CIRCLE_RADIUS=.6;
    /** The top speed of the upright swim, blocks a tick (2.21: ".05"). */
    public static final double SWIM_TOP=.05;
    /** A place's seahorses all have one colour: a cell of this many blocks (2.21: "a 64-block cell hash"). */
    public static final int CELL=64;

    /** The three morphs (2.21), in the order of the synced byte. */
    public enum Variant {YELLOW,BROWN,ORANGE}
    /** The two skins of a {@code SkinStates} pair (2.21): the greeting lifts each colour one tone. */
    public enum Skin {NORMAL,BRIGHT}

    // ---------------------------------------------------------------- what it holds

    /** A seagrass, a tall seagrass or a kelp block (the kelp head and the kelp stem both). */
    public static boolean holdable(BlockState state) {
        return state.is(Blocks.SEAGRASS)||state.is(Blocks.TALL_SEAGRASS)||state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT);
    }

    /** Where it goes to hold: of the free plants within {@link #HOLD_RANGE} (blocks) of the animal, the one with the lowest distance
     *  plus a jitter of up to two blocks, so a few seahorses in one meadow take DIFFERENT blades and are never all sent to the nearest
     *  one. {@code taken} says a blade is already held or already sought by another. Null when none is free. */
    public static BlockPos pickPlant(List<BlockPos> plants,Predicate<BlockPos> taken,double x,double y,double z,RandomSource random) {
        BlockPos best=null;double bestScore=Double.MAX_VALUE;
        for(var plant:plants) {
            double d=distance(plant.getX(),plant.getY(),plant.getZ(),x,y,z);
            if(d>HOLD_RANGE||taken.test(plant)) continue;
            double score=d+random.nextDouble()*2;
            if(score<bestScore) {bestScore=score;best=plant;}
        }
        return best;
    }

    private static double distance(int bx,int by,int bz,double x,double y,double z) {
        double dx=bx+.5-x,dy=by+.5-y,dz=bz+.5-z;
        return Math.sqrt(dx*dx+dy*dy+dz*dz);
    }

    /** Discard unreachable corners before reading blocks. Fetch seekers once for this pick,
     *  then keep the original per-blade box test in case a current swept a seeker away. */
    static <T> BlockPos pickFreePlant(Vec3 from,Predicate<BlockPos> waterPlant,Function<AABB,List<T>> nearby,
                                      Function<T,BlockPos> plant,Function<T,AABB> body,RandomSource random) {
        var centre=BlockPos.containing(from);
        var plants=plantsAround(centre,from,waterPlant);
        if(plants.isEmpty()) return null;
        double margin=HOLD_RANGE+2;
        var area=plants.size()==1?new AABB(plants.getFirst()).inflate(margin)
                :new AABB(centre).inflate(Math.ceil(HOLD_RANGE)+margin);
        var others=nearby.apply(area);
        return pickPlant(plants,cell->{
            for(var other:others)
                if(crowds(cell,plant.apply(other))&&new AABB(cell).inflate(margin).intersects(body.apply(other))) return true;
            return false;
        },from.x,from.y,from.z,random);
    }

    /** Whether the blade at {@code plant} is spoken for by an animal holding or seeking {@code other}: the same blade, or one so near
     *  (a block either way across, one up or down) that two seahorses would stand in each other. */
    public static boolean crowds(BlockPos plant,BlockPos other) {
        return other!=null&&Math.abs(plant.getX()-other.getX())<=1&&Math.abs(plant.getZ()-other.getZ())<=1
                &&Math.abs(plant.getY()-other.getY())<=1;
    }

    /** The plants of a box, filtered by a block test, nearest-first not required: the scan hands them to {@link #pickPlant}. */
    public static List<BlockPos> plantsAround(BlockPos centre,Predicate<BlockPos> isPlant) {
        return plantsAround(centre,null,isPlant);
    }

    private static List<BlockPos> plantsAround(BlockPos centre,Vec3 from,Predicate<BlockPos> isPlant) {
        var out=new ArrayList<BlockPos>();
        int r=(int)Math.ceil(HOLD_RANGE);
        for(int dx=-r;dx<=r;dx++) for(int dy=-r;dy<=r;dy++) for(int dz=-r;dz<=r;dz++) {
            if(from!=null&&distance(centre.getX()+dx,centre.getY()+dy,centre.getZ()+dz,from.x,from.y,from.z)>HOLD_RANGE) continue;
            var p=centre.offset(dx,dy,dz);
            if(isPlant.test(p)) out.add(p);
        }
        return out;
    }

    public static int holdTicks(RandomSource random) {return HOLD_MIN+random.nextInt(HOLD_MAX-HOLD_MIN+1);}
    public static int swimTicks(RandomSource random) {return SWIM_MIN+random.nextInt(SWIM_MAX-SWIM_MIN+1);}
    public static int snickTicks(RandomSource random) {return SNICK_MIN+random.nextInt(SNICK_MAX-SNICK_MIN+1);}

    /** The sway of a held blade, a per-plant phase (0..1) so two blades do not move as one; the same on both sides. */
    public static float swayPhase(BlockPos plant) {
        return (mix(plant.getX()*0x9E3779B1L+plant.getZ()*0x85EBCA77L+plant.getY()*0xC2B2AE3DL)&0xFFFF)/65536F;
    }
    /** The tilt (radians) of a held body at {@code age} ticks on the blade of phase {@code phase}: about 4 seconds a sway, 9 degrees. */
    public static float sway(float phase,float age) {
        return (float)(Math.sin((age/80F+phase)*Math.PI*2)*Math.toRadians(9));
    }

    /** The dorsal fin's flutter rate, 0..1: a gentle one while it holds, quick while it swims or dances. */
    public static float finRate(boolean holding,double speed) {
        if(holding) return .3F;
        return (float)Math.min(1,.55+speed/SWIM_TOP*.45);
    }

    // ---------------------------------------------------------------- the pair and the dawn greeting

    /** Whether a day time (ticks) is in the dawn window, day time 0 to 1200 of its day. */
    public static boolean isDawn(long dayTime) {
        long t=Math.floorMod(dayTime,DAY_LENGTH);
        return t>=DAWN_FROM&&t<DAWN_TO;
    }
    /** The day number of a day time: a pair greets once a day. */
    public static long dayIndex(long dayTime) {return Math.floorDiv(dayTime,DAY_LENGTH);}

    /** Whether one seahorse bonds with another: opposite sexes, neither yet bonded (to someone else). */
    public static boolean canBond(boolean male,boolean paired,boolean otherMale,boolean otherPaired) {
        return male!=otherMale&&!paired&&!otherPaired;
    }

    /** The whole greeting rule: dawn, a pair, within six, and not yet greeted today. Only with its pair, only at dawn. */
    public static boolean mayGreet(long dayTime,boolean hasPair,double pairDistance,long lastGreetDay) {
        return hasPair&&isDawn(dayTime)&&pairDistance<=GREET_RANGE&&lastGreetDay!=dayIndex(dayTime);
    }

    /** Where a dancer swims {@code ticks} into the greeting: on a circle of {@link #CIRCLE_RADIUS} round the midpoint, one full turn in
     *  {@link #GREET_TICKS}; {@code second} is the other of the two, half a turn round, so they stay across from each other. */
    public static double[] circlePoint(double midX,double midZ,int ticks,boolean second) {
        double a=Math.PI*2*ticks/GREET_TICKS+(second?Math.PI:0);
        return new double[]{midX+Math.cos(a)*CIRCLE_RADIUS,midZ+Math.sin(a)*CIRCLE_RADIUS};
    }

    // ---------------------------------------------------------------- one colour to a place

    /** The morph of the place at a block: a hash of the 64-block cell and the world seed, so a meadow is all one colour and the next
     *  meadow along is often another. */
    public static Variant variantAt(long seed,int blockX,int blockZ) {
        long cx=Math.floorDiv(blockX,CELL),cz=Math.floorDiv(blockZ,CELL);
        long h=mix(seed^(cx*0x9E3779B97F4A7C15L)^(cz*0xC2B2AE3D27D4EB4FL)^0x5EA40125EL);
        return Variant.values()[(int)Math.floorMod(h>>>17,(long)Variant.values().length)];
    }

    private static long mix(long z) {
        z=(z^(z>>>30))*0xBF58476D1CE4E5B9L;
        z=(z^(z>>>27))*0x94D049BB133111EBL;
        return z^(z>>>31);
    }
}
