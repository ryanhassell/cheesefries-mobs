package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** BIG FAUNA BF-B7 (1.8, 2.5). A WORN TRAIL: grass that a heavy animal keeps walking on turns to {@code dirt_path} at the
 *  {@link #PATH_AT}th pass, and goes back to grass when nobody has walked it for {@link #IDLE_REVERT} ticks (5 game days).
 *
 *  <ul>
 *  <li><b>A pass</b> is one trip over a cell, not one step: a cell takes one pass per {@link #PASS_GAP} ticks however many animals
 *      of a pod file over it, so a pod's one outing in the night is one pass and a trail wants three outings. A cell nobody
 *      walked for {@link #FORGET} ticks is forgotten (a footprint is not a trail).</li>
 *  <li><b>Only natural ground</b> ({@link NaturalSite}): {@code mobGriefing} on, every block within 3 natural, a per-chunk and a
 *      per-day quota. A plank, a cobblestone wall or a brick path near the cell refuses the path (the pass still counts).</li>
 *  <li><b>At most {@link #POD_CAP} path blocks to a pod</b>: the {@link SiteLedger} holds the booked reverts of kind
 *      {@link #LEDGER_KIND}; a new path is refused while that many lie within {@link #POD_RADIUS} blocks of the cell.</li>
 *  <li><b>Back to grass when idle.</b> The path is booked in the {@link SiteLedger} to revert {@link #IDLE_REVERT} ticks out, and
 *      every pass over a path cell BOOKS IT AGAIN {@link #IDLE_REVERT} ticks from that walk, so the clock counts idle days, not
 *      days since it was made. The ledger puts back the grass only if the cell still is the path the animal made.</li>
 *  </ul>
 *  The rules are pure over {@link Ground} ({@link #step}); {@link LevelGround} reads a server level. Generic: no animal is
 *  named; the {@link Book} of passes is in memory (a world reload forgets the footprints, never a booked path). */
public final class TrailWear {
    private TrailWear() {}

    /** Passes that wear a path. */
    public static final int PATH_AT=3;
    public static final long DAY_TICKS=SiteLedger.DAY_TICKS;
    /** Two passes over one cell are at least this many ticks apart (a pod's outing is one pass). */
    public static final long PASS_GAP=6000;
    /** Footprints are forgotten after this long without a pass (two days). */
    public static final long FORGET=2*DAY_TICKS;
    /** A path nobody walks goes back to grass after this long (five days). */
    public static final long IDLE_REVERT=5*DAY_TICKS;
    /** A walked path cell is booked again at most this often (the ledger is not rewritten every step). */
    public static final long TOUCH_EVERY=200;
    /** A pod wears at most this many path blocks within {@link #POD_RADIUS} blocks. */
    public static final int POD_CAP=24;
    public static final double POD_RADIUS=40;
    /** The cells the book of passes holds at most. */
    public static final int BOOK_MAX=1024;
    public static final String LEDGER_KIND="trail";
    /** A chunk may take sixteen path blocks a day and a level forty-eight (a trail takes nights to wear, never one outing). */
    public static final NaturalSite.Quota QUOTA=new NaturalSite.Quota(LEDGER_KIND,16,48);

    /** What a step did. */
    public enum Result {
        /** Not grass and not a path of ours (or no room above): nothing. */
        NONE,
        /** A pass was counted (or this pod's outing had counted it already); not yet {@link #PATH_AT}. */
        COUNTED,
        /** The pass wore the path: the block is now {@code dirt_path}. */
        PATH,
        /** A path of ours was walked: its idle clock restarted. */
        KEPT,
        /** Worn enough, but {@link NaturalSite} refused the place. */
        REFUSED,
        /** Worn enough, but the pod already has {@link #POD_CAP} path blocks near. */
        CAPPED
    }

    /** What the rules ask of the ground. */
    public interface Ground {
        /** A {@code grass_block} with the room above for an animal to walk on it. */
        boolean walkableGrass(BlockPos ground);
        /** A {@code dirt_path} that this system made and booked. */
        boolean madePath(BlockPos ground);
        /** {@link NaturalSite} without counting: whether a path may be worn here. */
        boolean allowed(BlockPos ground);
        /** How many booked trail blocks lie within {@code radius} of the cell. */
        int trailsNear(BlockPos ground,double radius);
        /** Wears the path, booked to revert at {@code revertAt}. False if it could not be (the ledger is full, the quota went). */
        boolean wear(BlockPos ground,long revertAt);
        /** Books a walked path cell again to revert at {@code revertAt}. */
        void touch(BlockPos ground,long revertAt);
    }

    /** The passes counted over cells. */
    public static final class Book {
        private final Map<Long,long[]> cells=new HashMap<>();      // key -> {passes, last pass tick, last touch tick}

        /** Counts a walk over a cell at {@code now}; returns the passes the cell has now. */
        public int walk(long key,long now) {
            var c=cells.get(key);
            if(c==null||now-c[1]>FORGET) {
                if(cells.size()>=BOOK_MAX) dropOldest();
                cells.put(key,new long[]{1,now,Long.MIN_VALUE});
                return 1;
            }
            if(now-c[1]>=PASS_GAP) {c[0]++;c[1]=now;}
            return (int)c[0];
        }
        public int passes(long key) {var c=cells.get(key);return c==null?0:(int)c[0];}
        public void forget(long key) {cells.remove(key);}
        public int size() {return cells.size();}
        /** Whether a path cell is due to be booked again (and notes that it was). */
        boolean touchDue(long key,long now) {
            var c=cells.get(key);
            if(c==null) {
                if(cells.size()>=BOOK_MAX) dropOldest();
                c=new long[]{0,now,Long.MIN_VALUE};
                cells.put(key,c);
            }
            if(c[2]!=Long.MIN_VALUE&&now-c[2]<TOUCH_EVERY) return false;
            c[2]=now;
            return true;
        }
        private void dropOldest() {
            long worst=Long.MAX_VALUE,key=0;
            for(Iterator<Map.Entry<Long,long[]>> it=cells.entrySet().iterator();it.hasNext();) {
                var e=it.next();
                if(e.getValue()[1]<worst) {worst=e.getValue()[1];key=e.getKey();}
            }
            cells.remove(key);
        }
    }

    // ---------------------------------------------------------------- the rule

    /** One walk over the ground block {@code ground} at game time {@code now}. */
    public static Result step(Book book,Ground g,BlockPos ground,long now) {
        long key=ground.asLong();
        if(g.madePath(ground)) {
            if(book.touchDue(key,now)) g.touch(ground,now+IDLE_REVERT);
            return Result.KEPT;
        }
        if(!g.walkableGrass(ground)) return Result.NONE;
        int passes=book.walk(key,now);
        if(passes<PATH_AT) return Result.COUNTED;
        if(!g.allowed(ground)) return Result.REFUSED;
        if(g.trailsNear(ground,POD_RADIUS)>=POD_CAP) return Result.CAPPED;
        if(!g.wear(ground,now+IDLE_REVERT)) return Result.REFUSED;
        book.forget(key);
        return Result.PATH;
    }

    /** How many of the ledger's reverts of kind {@link #LEDGER_KIND} lie within {@code radius} (horizontally) of a cell. */
    public static int trailsNear(java.util.List<SiteLedger.Revert> reverts,BlockPos at,double radius) {
        int n=0;
        for(var r:reverts) {
            if(!LEDGER_KIND.equals(r.kind())) continue;
            var p=r.at();
            double dx=p.getX()-at.getX(),dz=p.getZ()-at.getZ();
            if(dx*dx+dz*dz<=radius*radius) n++;
        }
        return n;
    }

    // ---------------------------------------------------------------- the world

    /** The ground of a server level. */
    public record LevelGround(ServerLevel level) implements Ground {
        @Override public boolean walkableGrass(BlockPos g) {
            if(!level.getBlockState(g).is(Blocks.GRASS_BLOCK)) return false;
            var above=level.getBlockState(g.above());
            return above.isAir()||above.canBeReplaced()&&above.getFluidState().isEmpty();
        }
        @Override public boolean madePath(BlockPos g) {
            if(!level.getBlockState(g).is(Blocks.DIRT_PATH)) return false;
            var ledger=SiteLedger.of(level);
            if(!ledger.booked(g)) return false;
            for(var r:ledger.reverts()) if(r.pos()==g.asLong()) return LEDGER_KIND.equals(r.kind());
            return false;
        }
        @Override public boolean allowed(BlockPos g) {return NaturalSite.check(level,g,QUOTA).ok();}
        @Override public int trailsNear(BlockPos g,double radius) {return TrailWear.trailsNear(SiteLedger.of(level).reverts(),g,radius);}
        @Override public boolean wear(BlockPos g,long revertAt) {
            var was=level.getBlockState(g);
            var path=Blocks.DIRT_PATH.defaultBlockState();
            var ledger=SiteLedger.of(level);
            if(!NaturalSite.claim(level,g,QUOTA).ok()) return false;
            if(!ledger.schedule(g,path,was,revertAt,LEDGER_KIND)) return false;
            level.setBlock(g,path,3);
            return true;
        }
        @Override public void touch(BlockPos g,long revertAt) {
            SiteLedger.of(level).schedule(g,Blocks.DIRT_PATH.defaultBlockState(),Blocks.GRASS_BLOCK.defaultBlockState(),revertAt,LEDGER_KIND);
        }
    }

    /** Whether a level can be read at a cell (the ground chunk is loaded). */
    public static boolean loaded(LevelReader level,BlockPos ground) {return level.hasChunkAt(ground);}
}
