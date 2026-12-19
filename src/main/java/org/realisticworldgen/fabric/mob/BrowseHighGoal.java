package org.realisticworldgen.fabric.mob;

import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntBinaryOperator;

/** LARGE FAUNA 2 LF2-B1 (giraffe.md 5). EATS WHERE NOTHING ELSE REACHES: a hungry animal goes under a leaf whose underside hangs between
 *  {@link #LOW} and {@link #HIGH} blocks over its feet, puts its neck up and wraps the leaf with its tongue for {@link #BROWSE_MIN} to
 *  {@link #BROWSE_MAX} ticks. It NIBBLES: no block is ever changed.
 *
 *  <p><b>Who looks.</b> Only the animal holding the herd's capacity-{@link #WATCH_CAPACITY} {@link #WATCH} claim looks, and only once in
 *  {@link #LOOK_EVERY} ticks: a {@code 9 x 9} square of heightmap PAIRS ({@code MOTION_BLOCKING} against {@code MOTION_BLOCKING_NO_LEAVES}, as
 *  {@code RestGoal} finds a leaf roof), then at most {@link #READS_DOWN} block reads down each leafy column for the leaf bottom. It keeps up to
 *  {@link #KEEP} leaf cells in a per-level store for the herd (a herd is the animals sharing one {@link #GRID}-block grid cell), and each animal claims
 *  ONE through {@link LooseSpots} at capacity {@link #LEAF_CAPACITY}, so twelve giraffes are never under one leaf.
 *
 *  <p>Everything that decides is pure ({@link #inBand}, {@link #leafBottom}, {@link #find}) and counts its reads, so the test drives the real rules. */
public final class BrowseHighGoal extends Goal {
    /** The herd's looking claim and a leaf cell's claim (LF2 kinds 110 and 111). */
    public static final byte WATCH=110,LEAF=111;
    public static final int WATCH_CAPACITY=1,LEAF_CAPACITY=1;
    /** Ticks between two looks of the one watcher; the half-width of the square (9 x 9); block reads down a leafy column; the leaf bottom's band over the
     *  feet; how many leaf cells the watcher keeps. */
    public static final int LOOK_EVERY=100,HALF=4,READS_DOWN=3,LOW=3,HIGH=6,KEEP=6;
    /** How long the neck stays up, in ticks (the tongue wraps 60 to 100); how long a kept list stays good; the pause after a meal or a fruitless look. */
    public static final int BROWSE_MIN=60,BROWSE_MAX=100,STORE_TTL=1200,AFTER_MEAL=100,AFTER_NOTHING=400;
    /** A herd's grid cell, in blocks. */
    public static final int GRID=48;
    /** The share of a meal a giraffe takes from low shrub when the look found no leaf in reach (so an empty country never holds its hunger up for ever). */
    public static final float SCRUB_SHARE=.35F;

    /** The animal that shows the neck-up pose. */
    public interface Browser {void setBrowsing(boolean on);}

    // ---------------------------------------------------------------- the pure rules

    /** Whether a leaf bottom this high is in the band: between feet + {@link #LOW} and feet + {@link #HIGH}. */
    public static boolean inBand(int bottomY,int feetY) {
        int d=bottomY-feetY;
        return d>=LOW&&d<=HIGH;
    }
    /** What a column's block reads say about its leaf: {@code top} is the {@code MOTION_BLOCKING} height (the first free y over the highest blocker). Reads
     *  y = top-1, top-2, top-3 at most (counted in {@code reads[0]}); returns the y of the LOWEST leaf of the run on top, or -1 when the top is not a leaf or
     *  the run does not end in {@link #READS_DOWN} reads (a canopy too thick to know its bottom). */
    public static int leafBottom(int top,java.util.function.IntPredicate leafAt,int[] reads) {
        int y=top-1;
        reads[0]++;
        if(!leafAt.test(y)) return -1;
        while(reads[0]<READS_DOWN) {
            reads[0]++;
            if(!leafAt.test(y-1)) return y;
            y--;
        }
        return -1;
    }
    /** What {@link #find} counts, for the test: heightmap pairs read, block reads. */
    public static final class Reads {public int pairs,blocks;}
    /** The leaf cells the 9 x 9 square over {@code (cx, cz)} has in the band for an animal standing at {@code feetY}: up to {@link #KEEP}, the nearest first
     *  (ties and near ties shuffled by {@code random}). {@code top} and {@code noLeaves} are the two heightmaps. */
    public static List<BlockPos> find(int cx,int cz,int feetY,IntBinaryOperator top,IntBinaryOperator noLeaves,java.util.function.Predicate<BlockPos> leafAt,
                                      RandomSource random,Reads reads) {
        var found=new ArrayList<BlockPos>();
        var jitter=new HashMap<BlockPos,Double>();
        var one=new int[1];
        for(int dx=-HALF;dx<=HALF;dx++) for(int dz=-HALF;dz<=HALF;dz++) {
            int x=cx+dx,z=cz+dz;
            int t=top.applyAsInt(x,z),g=noLeaves.applyAsInt(x,z);
            if(reads!=null) reads.pairs++;
            if(t<=g) continue;                          // nothing but ground and trunks: no leaf over this column
            one[0]=0;
            int bottom=leafBottom(t,y->leafAt.test(new BlockPos(x,y,z)),one);
            if(reads!=null) reads.blocks+=one[0];
            if(bottom<0||!inBand(bottom,feetY)) continue;
            var cell=new BlockPos(x,bottom,z);
            found.add(cell);
            jitter.put(cell,random.nextDouble()*1.5);
        }
        found.sort(Comparator.comparingDouble((BlockPos c)->Math.sqrt((c.getX()-cx)*(double)(c.getX()-cx)+(c.getZ()-cz)*(double)(c.getZ()-cz))+jitter.get(c)));
        return found.size()>KEEP?new ArrayList<>(found.subList(0,KEEP)):found;
    }
    /** The grid cell a herd's claim and list sit on. */
    public static BlockPos anchor(BlockPos at) {
        return new BlockPos(Math.floorDiv(at.getX(),GRID)*GRID,0,Math.floorDiv(at.getZ(),GRID)*GRID);
    }
    /** Whether this animal is the one that looks now: it holds the herd's {@link #WATCH} claim (taking it when it is free), and its last look is
     *  {@link #LOOK_EVERY} old. {@code claims.claim} refreshes a claim it already holds. */
    public static boolean mayLook(Spots.Claims claims,BlockPos anchor,java.util.UUID who,long now,long lastLook) {
        return claims.claim(anchor,WATCH,who,WATCH_CAPACITY,now)&&now-lastLook>=LOOK_EVERY;
    }

    // ---------------------------------------------------------------- the herd's list

    private record Kept(List<BlockPos> cells,long at) {}
    private static final Map<Level,Map<Long,Kept>> STORE=new WeakHashMap<>();
    static synchronized void keep(Level level,BlockPos anchor,List<BlockPos> cells,long now) {
        var map=STORE.computeIfAbsent(level,l->new HashMap<>());
        if(map.size()>64) map.values().removeIf(k->now-k.at()>STORE_TTL);
        if(map.size()>64) map.clear();
        map.put(anchor.asLong(),new Kept(List.copyOf(cells),now));
    }
    /** The herd's kept cells, or an empty list when none were kept or they are old. */
    public static synchronized List<BlockPos> kept(Level level,BlockPos anchor,long now) {
        var map=STORE.get(level);
        var k=map==null?null:map.get(anchor.asLong());
        return k==null||now-k.at()>STORE_TTL?List.of():k.cells();
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Mind mind;
    private final double speed;
    private final Browser browser;
    private int gate,length,browsed,cool;
    private long lastLook=-LOOK_EVERY;
    private BlockPos cell;
    private Spots.Approach approach;
    private boolean gaveUp;

    public BrowseHighGoal(PathfinderMob mob,Mind mind,double speed,Browser browser) {
        this.mob=mob;this.mind=mind;this.speed=speed;this.browser=browser;
        this.gate=1+Math.floorMod(mob.getUUID().hashCode(),20);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()) return false;
        if(cool>0) {cool--;return false;}
        if(--gate>0) return false;
        gate=20;
        if(!mind.wants(Mind.Need.HUNGER)||mind.fear()>=.3F) return false;
        var level=mob.level();
        long now=level.getGameTime();
        var anchor=anchor(mob.blockPosition());
        var claims=Spots.Claims.of(level);
        if(mayLook(claims,anchor,mob.getUUID(),now,lastLook)) {
            lastLook=now;
            var l=(LevelReader)level;
            var cells=find(mob.getBlockX(),mob.getBlockZ(),mob.getBlockY(),
                    (x,z)->Heights.free(l,Heightmap.Types.MOTION_BLOCKING,x,z),(x,z)->Heights.free(l,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),
                    c->l.getBlockState(c).is(BlockTags.LEAVES),mob.getRandom(),null);
            keep(level,anchor,cells,now);
            if(cells.isEmpty()) {mind.ate(null,SCRUB_SHARE);cool=AFTER_NOTHING/20;return false;}
        }
        var cells=kept(level,anchor,now);
        if(cells.isEmpty()) return false;
        var pick=LooseSpots.pickClaimed(mob.getRandom(),cells,claims,LEAF,LEAF_CAPACITY,mob.getUUID(),
                c->-Math.hypot(c.getX()-mob.getX(),c.getZ()-mob.getZ()),LooseSpots.NEAR_TEMP,now);
        if(pick==null) return false;
        if(!level.getBlockState(pick).is(BlockTags.LEAVES)) {claims.release(pick,LEAF,mob.getUUID());return false;}
        cell=pick;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return cell!=null&&!gaveUp&&browsed<length&&mind.fear()<.5F&&mob.level().getBlockState(cell).is(BlockTags.LEAVES);
    }
    @Override public void start() {
        browsed=0;gaveUp=false;
        length=BROWSE_MIN+mob.getRandom().nextInt(BROWSE_MAX-BROWSE_MIN+1);
        int ground=Heights.free(mob.level(),Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,cell.getX(),cell.getZ());
        approach=Spots.approach(mob,new Vec3(cell.getX()+.5,ground,cell.getZ()+.5),speed);
    }
    @Override public void stop() {
        browser.setBrowsing(false);
        if(cell!=null) {
            Spots.Claims.of(mob.level()).release(cell,LEAF,mob.getUUID());
            if(browsed>=length) mind.ate(cell);
        }
        cell=null;approach=null;
        cool=AFTER_MEAL/20;
        mob.getNavigation().stop();
    }
    @Override public void tick() {
        mob.getLookControl().setLookAt(cell.getX()+.5,cell.getY()+.5,cell.getZ()+.5);
        if(approach.state()==Spots.State.MOVING) {
            if(approach.tick()==Spots.State.GAVE_UP) gaveUp=true;
            if(approach.state()==Spots.State.MOVING) return;
        }
        if(approach.state()==Spots.State.GAVE_UP) {gaveUp=true;return;}
        browser.setBrowsing(true);
        browsed++;
        if(browsed%20==0) Spots.Claims.of(mob.level()).refresh(cell,LEAF,mob.getUUID(),mob.level().getGameTime());
    }
}
