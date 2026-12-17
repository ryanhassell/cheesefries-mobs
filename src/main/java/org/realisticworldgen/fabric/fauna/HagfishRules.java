package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.realisticworldgen.fabric.WhaleFallBlock;
import org.realisticworldgen.fabric.WhaleFallBlocks;

import java.util.LinkedHashMap;
import java.util.Map;

/** MORE FAUNA MF-B14 (hagfish.md 5 to 6). The hagfish's numbers and its pure rules, so a test reads them without an entity.
 *
 *  <ul>
 *  <li><b>The slime.</b> A strike with an attacker bursts slime once (the cooldown is {@code StrikeBurst}'s, {@link #SLIME_COOLDOWN}
 *      ticks); for {@link #FRESH_FOR} ticks after a burst the body is coated, and a blow slips ({@link #blow}: halved). After
 *      the cloud ({@link #BURST_TICKS}) it ties its knot ({@link #KNOT_TICKS}), then it runs.</li>
 *  <li><b>The meal.</b> {@link Meals}: sated {@link #SATED_FOR} ticks after {@link #MEALS} mouthfuls.</li>
 *  <li><b>The feast.</b> {@link FallCap}: every {@link #BITES_PER_STEP}th bite at a fall steps one flesh block on, at most
 *      {@link #DAY_CAP} steps a day per fall, over at most {@link #FALLS} falls kept; {@link #step} is the whole block change,
 *      behind the mobGriefing gate, on flesh only.</li>
 *  </ul> */
public final class HagfishRules {
    private HagfishRules() {}

    /** The slime's regrowth, in ticks (5 minutes). */
    public static final int SLIME_COOLDOWN=6000;
    /** Ticks after a burst that the body is still coated and a blow slips. */
    public static final int FRESH_FOR=100;
    /** A burst's shudder, then the knot, in ticks. */
    public static final int BURST_TICKS=10,KNOT_TICKS=40;
    /** The share of a blow a slimed hagfish takes. */
    public static final float SLIPPED=.5F;
    /** Mouthfuls before it is sated, and for how long (5 minutes). */
    public static final int MEALS=8,SATED_FOR=6000;
    /** Falls the cap remembers, steps a day per fall, and the bite that earns a step. */
    public static final int FALLS=48,DAY_CAP=32,BITES_PER_STEP=40;
    /** Ticks a day, for the cap's day number. */
    public static final long DAY=24000L;

    /** Pure: what a blow comes to. A body coated by a burst fewer than {@link #FRESH_FOR} ticks ago takes {@link #SLIPPED} of it;
     *  {@code slimedAt} is the game time of the last burst ({@link Long#MIN_VALUE} for never). */
    public static float blow(long slimedAt,long now,float amount) {return fresh(slimedAt,now)?amount*SLIPPED:amount;}
    public static boolean fresh(long slimedAt,long now) {return slimedAt!=Long.MIN_VALUE&&now-slimedAt>=0&&now-slimedAt<FRESH_FOR;}
    /** Ticks since the last burst, or a huge number for never. */
    public static long since(long slimedAt,long now) {return slimedAt==Long.MIN_VALUE?Long.MAX_VALUE/2:now-slimedAt;}
    /** Whether it is still in the burst or the knot (it does not run until the knot is tied). */
    public static boolean tying(long slimedAt,long now) {return since(slimedAt,now)<BURST_TICKS+KNOT_TICKS;}

    /** Pure: the mouthfuls and the satiety clock. */
    public static final class Meals {
        private int count;
        private long satedUntil=Long.MIN_VALUE;
        /** One mouthful at {@code now}; the {@link #MEALS}th makes it sated for {@link #SATED_FOR}. */
        public void eat(long now) {
            if(++count>=MEALS) {count=0;satedUntil=now+SATED_FOR;}
        }
        public boolean sated(long now) {return satedUntil!=Long.MIN_VALUE&&now<satedUntil;}
        public int count() {return count;}
        public long satedUntil() {return satedUntil;}
        public void restore(int count,long satedUntil) {this.count=count;this.satedUntil=satedUntil;}
    }

    /** Pure: the per-fall daily cap of the hagfish's steps. Bounded to {@link #FALLS} falls (the oldest forgotten). */
    public static final class FallCap {
        private static final class Entry {long day=Long.MIN_VALUE;int steps,bites;}
        private final Map<Long,Entry> falls=new LinkedHashMap<>(16,.75F,true) {
            @Override protected boolean removeEldestEntry(Map.Entry<Long,FallCap.Entry> eldest) {return size()>FALLS;}
        };
        /** One bite at the fall keyed {@code key} on day {@code day}: true when this bite steps a block on (every
         *  {@link #BITES_PER_STEP}th, and the day's {@link #DAY_CAP} not yet reached). A new day starts the count again. */
        public synchronized boolean bite(long key,long day) {
            var e=falls.computeIfAbsent(key,k->new Entry());
            if(e.day!=day) {e.day=day;e.steps=0;e.bites=0;}
            if(++e.bites<BITES_PER_STEP) return false;
            e.bites=0;
            if(e.steps>=DAY_CAP) return false;
            e.steps++;
            return true;
        }
        public synchronized int steps(long key,long day) {
            var e=falls.get(key);
            return e==null||e.day!=day?0:e.steps;
        }
        public synchronized int size() {return falls.size();}
        /** The key of a fall: its column. */
        public static long key(BlockPos body) {return ((long)body.getX()<<32)^(body.getZ()&0xFFFFFFFFL);}
    }
    private static final java.util.Map<net.minecraft.world.level.Level,FallCap> CAPS=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    /** The cap of one level. */
    public static FallCap capOf(ServerLevel level) {return CAPS.computeIfAbsent(level,l->new FallCap());}

    /** The one block change the hagfish makes: the age of ONE flesh block (never bone, never any other block) within 2 columns
     *  and 3 rows of {@code body} goes one step on, the way the random tick would ({@link WhaleFallBlock#age}), once this bite
     *  has earned it from {@code cap}. Nothing at all when {@code griefing} is false (mobGriefing). True when a block changed. */
    public static boolean step(ServerLevel level,BlockPos body,boolean griefing,FallCap cap,long day) {
        if(!griefing) return false;
        BlockPos flesh=flesh(level,body);
        if(flesh==null) return false;
        if(!cap.bite(FallCap.key(body),day)) return false;
        WhaleFallBlock.age(level,flesh,level.getBlockState(flesh));
        return true;
    }
    /** The first flesh block (the fall, not its bone) within 2 columns and 3 rows of {@code body}, or null. */
    public static BlockPos flesh(ServerLevel level,BlockPos body) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int dy=-3;dy<=3;dy++) for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            cursor.set(body.getX()+dx,body.getY()+dy,body.getZ()+dz);
            if(level.getBlockState(cursor).is(WhaleFallBlocks.WHALE_FALL)) return cursor.immutable();
        }
        return null;
    }
}
