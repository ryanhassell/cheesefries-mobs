package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/** VU-F1. THE POOL: the colony of blind squat lobsters that shares one pool of still water, and the three pure rules that
 *  make a colony cheap and loose. Nothing here touches the game: members are an interface, the world is a {@link Sense},
 *  so every rule is unit-tested without a level.
 *
 *  <b>One check per pool.</b> The colony's fright is ONE question asked of the world every {@link #CHECK_EVERY} ticks for
 *  the whole pool, however many lobsters sit in it: every member calls {@link #check} each tick, which is a long compare,
 *  and the first to call after the window opens does the work ({@link #checks()} counts it). A pool of sixteen costs what
 *  a pool of two does.
 *
 *  <b>Loose crawl.</b> {@link #pick} chooses where a lobster crawls to: a heading of its own (its individual number
 *  biases it) and a length of one to three blocks, kept {@link #APART} from every spot another member stands on or is
 *  crawling to ({@link #spots}). A group therefore spreads over the pool floor and never piles onto one block. */
public final class SquatLobsterPool {
    /** What the pool needs of one lobster. */
    public interface Member {
        double px();
        double py();
        double pz();
        boolean alive();
        /** Flick away from a disturbance at (x, z): a hop of one to two blocks. */
        void scatterFrom(double x,double z);
    }
    /** What one look at the world found: whether anything stirs within {@link #NEAR} of a member (the whole colony freezes),
     *  and where something ENTERED the water (the members near it scatter), each as {x, z}. */
    public record Stir(boolean freeze,List<double[]> entered) {
        public static final Stir NONE=new Stir(false,List.of());
    }
    /** The world, as a pool sees it: one call per check, handed the live member list. */
    @FunctionalInterface public interface Sense {Stir sense(List<Member> members);}

    /** Ticks between two checks of one pool, how long a fright holds the colony still, and the cap on a pool. */
    public static final int CHECK_EVERY=20,FREEZE_TICKS=40,MAX_MEMBERS=16;
    /** A player or mob moving this close to a lobster freezes its colony; an entry into the water this close scatters it. */
    public static final double NEAR=3,SCATTER_REACH=3;
    /** A lobster joins a pool whose nearest member is within this many blocks, else it founds a pool of its own. */
    public static final double JOIN_RADIUS=8;
    /** Spots stay this far apart (blocks) so a colony spreads. */
    public static final double APART=1.0;

    private final List<Member> members=new ArrayList<>();
    private final Map<Member,double[]> spots=new IdentityHashMap<>();
    private final java.util.Set<Integer> wet=new java.util.HashSet<>();
    private long nextCheck=Long.MIN_VALUE,frozenUntil=Long.MIN_VALUE;
    private int checks;

    public int size() {return members.size();}
    public int checks() {return checks;}
    public boolean full() {return members.size()>=MAX_MEMBERS;}
    public boolean frozen(long time) {return time<frozenUntil;}
    /** The ids of the entities seen in the water at the last check: an entity IN the water now and not in this set has just entered. */
    public java.util.Set<Integer> wet() {return wet;}
    public List<Member> members() {return Collections.unmodifiableList(members);}

    /** The pool's ONE check, run by whichever member asks first after the window opens; false for everyone else. */
    public boolean check(long time,Sense sense) {
        if(time<nextCheck) return false;
        nextCheck=time+CHECK_EVERY;
        checks++;
        var stir=sense.sense(Collections.unmodifiableList(members));
        if(stir.freeze()) frozenUntil=time+FREEZE_TICKS;
        for(var at:stir.entered()) {
            frozenUntil=Math.max(frozenUntil,time+FREEZE_TICKS/2);
            for(var m:new ArrayList<>(members)) {
                double dx=m.px()-at[0],dz=m.pz()-at[1];
                if(dx*dx+dz*dz<=SCATTER_REACH*SCATTER_REACH) m.scatterFrom(at[0],at[1]);
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------- spots (the loose crawl)

    public void reserve(Member who,double x,double z) {spots.put(who,new double[]{x,z});}
    public void release(Member who) {spots.remove(who);}
    /** Every spot another member holds: where it stands and where it is crawling to. */
    public List<double[]> spots(Member except) {
        var out=new ArrayList<double[]>();
        for(var m:members) {
            if(m==except||!m.alive()) continue;
            out.add(new double[]{m.px(),m.pz()});
            var held=spots.get(m);
            if(held!=null) out.add(held);
        }
        return out;
    }

    /** Where a lobster at (x, z) with this individual number (0 to 1) crawls: a heading biased by the individual, one to
     *  three blocks, the candidate FARTHEST from every taken spot and at least {@link #APART} from all of them; null when
     *  the floor is too crowded to move (it simply stays). {@code taken} may be empty, which is the only way two members
     *  ever pick the same block. */
    public static double[] pick(Random random,double x,double z,double individual,List<double[]> taken) {
        double base=individual*Math.PI*2;
        double[] best=null;double bestGap=-1;
        for(int tries=0;tries<12;tries++) {
            // Half the tries lean on the lobster's own heading, half go anywhere: each animal has a way it tends to go.
            double heading=tries%2==0?base+random.nextGaussian()*.9:random.nextDouble()*Math.PI*2;
            double length=1+random.nextDouble()*2;
            double tx=x+Math.cos(heading)*length,tz=z+Math.sin(heading)*length;
            double gap=Double.MAX_VALUE;
            for(var spot:taken) gap=Math.min(gap,Math.hypot(spot[0]-tx,spot[1]-tz));
            if(gap<APART) continue;
            if(gap>bestGap) {bestGap=gap;best=new double[]{tx,tz};}
        }
        return best;
    }

    // ------------------------------------------------------------------------------------------- the registry of pools

    private static final Map<Object,List<SquatLobsterPool>> BY_LEVEL=new WeakHashMap<>();

    /** Join the pool nearest the member within {@link #JOIN_RADIUS} that is not full, or found one. */
    public static synchronized SquatLobsterPool join(Object level,Member who) {
        var pools=BY_LEVEL.computeIfAbsent(level,k->new ArrayList<>());
        SquatLobsterPool best=null;double bestD=JOIN_RADIUS*JOIN_RADIUS;
        for(var pool:pools) {
            if(pool.full()) continue;
            double d=pool.nearest2(who.px(),who.pz());
            if(d<bestD) {bestD=d;best=pool;}
        }
        if(best==null) {best=new SquatLobsterPool();pools.add(best);}
        best.members.add(who);
        return best;
    }
    public static synchronized void leave(Object level,SquatLobsterPool pool,Member who) {
        if(pool==null) return;
        pool.members.removeIf(m->m==who);
        pool.spots.remove(who);
        if(pool.members.isEmpty()) {
            var pools=BY_LEVEL.get(level);
            if(pools!=null) pools.remove(pool);
        }
    }
    /** How many lobsters live within {@link #JOIN_RADIUS} of (x, z): the count the spawn rule caps at {@link #MAX_MEMBERS}. */
    public static synchronized int crowd(Object level,double x,double z) {
        int n=0;
        var pools=BY_LEVEL.get(level);
        if(pools==null) return 0;
        for(var pool:pools) if(pool.nearest2(x,z)<JOIN_RADIUS*JOIN_RADIUS) n+=pool.members.size();
        return n;
    }
    private double nearest2(double x,double z) {
        double best=Double.MAX_VALUE;
        for(var m:members) {
            double dx=m.px()-x,dz=m.pz()-z;
            best=Math.min(best,dx*dx+dz*dz);
        }
        return best;
    }

    // ------------------------------------------------------------------------------------------- the water's rule

    /** Whether a block is hot (magma, lava). */
    @FunctionalInterface public interface Hot {boolean at(int x,int y,int z);}
    /** Whether any block within {@code reach} of (x, y, z), a cube of 2 reach + 1 a side, is hot: the lobster neither
     *  spawns nor crawls there. */
    public static boolean nearHeat(Hot hot,int x,int y,int z,int reach) {
        for(int dx=-reach;dx<=reach;dx++) for(int dy=-reach;dy<=reach;dy++) for(int dz=-reach;dz<=reach;dz++)
            if(hot.at(x+dx,y+dy,z+dz)) return true;
        return false;
    }
}
