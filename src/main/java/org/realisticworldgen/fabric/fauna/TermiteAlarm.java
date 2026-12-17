package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** TM-M2, TERMITE-OVERHAUL 3A.4. THE ALARM, PURE: what a break at a mound does to the nests round it, and how a soldier fights.
 *  Written over {@link Scene} and plain numbers, so the entity, the real server level and a test run one set of rules and a test
 *  counts every ask.
 *
 *  <ul>
 *  <li>A BREACH ({@link #breach}): a player breaks a mound block, comb, scar or nest, or an animal tears a wall, within
 *      {@link #BOX_X} x {@link #BOX_Y} x {@link #BOX_Z} of a nest. Every stored worker of that nest comes out at once as a SOLDIER,
 *      and bodies of that nest already out turn soldier.</li>
 *  <li>WHERE: at the broken block's own opening (that cell, now air, or the torn cell); when it is not passable, at the nest's open
 *      face. With no pathfinder a body from a door on the far side would walk into the wall and a digging player would see nothing.</li>
 *  <li>THE CAP HOLDS: bodies are counted in the box round the breach and stored workers come out nearest nest first only up to
 *      {@link TermiteNests#PLAYER_CAP}. The rest stay numbers in their nests.</li>
 *  <li>QUIET AFTER: a nest breached less than {@link #REBREACH} ticks ago brings none out.</li>
 *  <li>AN ANIMAL'S TEAR with no player within {@link #PLAYER_NEAR} (a spectator is not one): nothing spawns, no count changes and no
 *      cooldown starts. With one: up to {@link #TEAR_SOLDIERS} come out at the tear, mill about and nip nothing.</li>
 *  <li>A SOLDIER ({@link Fight}) lasts {@link #FIGHT_TICKS}, stays within {@link #LEASH} of the breach, moves at
 *      {@link #SPEED_FACTOR} x the walk, nips ONCE (the entity does the nip) and then goes home alive. It heads for the player who
 *      broke the block and for nobody else; a spectator is never its target.</li>
 *  </ul> */
public final class TermiteAlarm {
    private TermiteAlarm() {}

    /** The breach box about a nest, blocks each way: narrower than a hive's 8 x 6 x 8 because mounds stand about 20 apart, and taller
     *  because a mound is. */
    public static final int BOX_X=5,BOX_Y=7,BOX_Z=5;
    /** How long a soldier fights, and how far from the breach it stays, blocks. */
    public static final int FIGHT_TICKS=300;
    public static final double LEASH=8;
    /** A soldier walks this much faster than a forager (the wanted-position speed modifier). */
    public static final double SPEED_FACTOR=1.5;
    /** A nest breached again within this many ticks of its last brings none out. */
    public static final int REBREACH=200;
    /** An animal's tear brings out at most this many. */
    public static final int TEAR_SOLDIERS=3;
    /** A player must be this near an animal's tear (and not a spectator) for anything to come out. */
    public static final double PLAYER_NEAR=48;
    /** A nip lands from this near (horizontal) and within this height. */
    public static final double NIP_REACH=.75,NIP_HEIGHT=2.0;
    /** An eater within this far takes a body 1 time in {@link #EAT_ONE_IN}, at each 20-tick check. */
    public static final double EAT_RANGE=1.5;
    public static final int EAT_ONE_IN=4;
    /** The pangolin and the anteater take one body within this far on each feed (no chase). */
    public static final double FED_RANGE=3;
    /** A milling soldier picks a new spot this often, within this far of the breach. */
    public static final int MILL_EVERY=40;
    public static final double MILL_RADIUS=4;
    /** The same no-progress rule as the walk, in ticks, for a soldier. */
    public static final int STALL_TICKS=60;

    /** Whether a break at {@code at} is within the breach box of a nest at {@code nest}. */
    public static boolean inBox(BlockPos nest,BlockPos at) {
        return Math.abs(at.getX()-nest.getX())<=BOX_X&&Math.abs(at.getY()-nest.getY())<=BOX_Y&&Math.abs(at.getZ()-nest.getZ())<=BOX_Z;
    }

    /** Whether breaking this block raises the alarm at all. A nest taken whole with silk touch (not in creative, where nothing is
     *  carried) is taken as a beehive is taken: no alarm. */
    public static boolean alarms(boolean brokenIsNest,boolean silkTouch,boolean creative) {
        return !(brokenIsNest&&silkTouch&&!creative);
    }

    /** A nest as a breach sees it. */
    public interface Hive {
        long key();
        BlockPos pos();
        /** How many are alive, the refill included. Writes nothing. */
        int workers(long now);
        /** False when it was breached less than {@link #REBREACH} ticks ago. */
        boolean calm(long now);
        /** Remember a breach at {@code now} (not saved). */
        void breached(long now);
        /** The nest's own open face, or null: sealed, or the nest block is gone. */
        Direction door();
    }
    /** A body already out, as a breach sees it. */
    public interface Body {
        long nestKey();
        /** Turns it soldier (the scene knows the breach and the player). */
        void turn();
    }
    /** The world as a breach sees it. */
    public interface Scene {
        long now();
        /** Whether a player who is not a spectator is within {@link #PLAYER_NEAR} of the cell. */
        boolean playerNear(BlockPos at);
        /** The nests that can hold a block within the breach box, found in loaded chunks only (never loads one). */
        List<? extends Hive> hivesNear(BlockPos at);
        /** The bodies out in the box round the breach: the one entity query. */
        List<? extends Body> bodiesOut(BlockPos at);
        /** Whether a body can stand in the cell: air or a replaceable plant, no fluid. */
        boolean passable(BlockPos cell);
        /** Sends one soldier out of {@code hive} at {@code cell}; {@code door} is the face it goes home to (may be null). */
        void send(Hive hive,BlockPos cell,Direction door);
    }

    /** What a breach did: soldiers sent out, bodies already out turned, nests that were alarmed, nests that were quiet or sealed. */
    public record Result(int sent,int turned,int alarmed,int quiet,int sealed) {}

    /** One breach at {@code opening}. {@code gone} is the nest block that was itself broken (its block entity from the event, whose
     *  count is read as it stood) or null; {@code tear} is an animal's tear, not a player's break. */
    public static Result breach(Scene s,BlockPos opening,Hive gone,boolean tear) {
        if(tear&&!s.playerNear(opening)) return new Result(0,0,0,0,0);
        long now=s.now();
        var hives=new ArrayList<Hive>();
        if(gone!=null&&inBox(gone.pos(),opening)) hives.add(gone);
        for(var h:s.hivesNear(opening))
            if(inBox(h.pos(),opening)&&(gone==null||h.key()!=gone.key())) hives.add(h);
        if(hives.isEmpty()) return new Result(0,0,0,0,0);
        hives.sort(Comparator.comparingDouble((Hive h)->h.pos().distSqr(opening)).thenComparingLong(Hive::key));
        var out=s.bodiesOut(opening);
        int room=Math.max(0,TermiteNests.PLAYER_CAP-out.size());
        int tearLeft=tear?TEAR_SOLDIERS:Integer.MAX_VALUE;
        int sent=0,turned=0,alarmed=0,quiet=0,sealed=0;
        for(var hive:hives) {
            if(!hive.calm(now)) {quiet++;continue;}
            hive.breached(now);
            alarmed++;
            int mine=0;
            for(var b:out) if(b.nestKey()==hive.key()) {mine++;if(!tear) {b.turn();turned++;}}
            int stored=Math.max(0,hive.workers(now)-mine);
            int n=Math.min(Math.min(stored,room),tearLeft);
            if(n<=0) continue;
            Direction door=hive.door();
            BlockPos cell;
            if(s.passable(opening)) cell=opening;
            else if(door!=null) cell=hive.pos().relative(door);
            else {sealed++;continue;}
            for(int i=0;i<n;i++) s.send(hive,cell,door);
            sent+=n;room-=n;tearLeft-=n;
        }
        return new Result(sent,turned,alarmed,quiet,sealed);
    }

    // ---------------------------------------------------------------- the soldier's fight, pure

    /** One soldier's fight: {@link #tick} answers where to steer, or null to stand. It chases the player it was given within
     *  {@link #LEASH} of the breach, or mills about the breach within {@link #MILL_RADIUS} when it has none (an animal's tear, or the
     *  player gone or a spectator). It is over after {@link #FIGHT_TICKS}, after its one nip, or when a wall stops it. */
    public static final class Fight {
        private final double bx,by,bz;
        private final boolean chase;
        private int age,stallAge,pickAge=-MILL_EVERY,reads,nips;
        private boolean over,contact,hasSpot;
        private double sx,sy,sz,snapX,snapZ;
        private boolean snapped;

        /** {@code chase}: it was given a player to go for. */
        public Fight(double breachX,double breachY,double breachZ,boolean chase) {
            this.bx=breachX;this.by=breachY;this.bz=breachZ;this.chase=chase;
        }
        public boolean over() {return over;}
        /** The player is within a nip's reach this tick and no nip has been given: the entity does the nip, then calls {@link #nipped}. */
        public boolean contact() {return contact;}
        public int age() {return age;}
        public int groundReads() {return reads;}
        public int nips() {return nips;}
        public boolean chases() {return chase;}
        /** The one nip was given: it goes home. */
        public void nipped() {nips++;over=true;}

        /** One tick at {@code x,y,z}. {@code who} is the player's {x,y,z} or null. */
        public TermiteWalk.Target tick(double x,double y,double z,double[] who,TermiteWalk.Ground ground,RandomSource random) {
            contact=false;
            if(over) return null;
            if(++age>=FIGHT_TICKS) {over=true;return null;}
            if(chase&&who!=null) {
                double px=who[0],pz=who[2];
                double dxp=x-px,dzp=z-pz;
                boolean inLeash=Math.hypot(px-bx,pz-bz)<=LEASH;
                if(nips==0&&inLeash&&dxp*dxp+dzp*dzp<=NIP_REACH*NIP_REACH&&Math.abs(y-who[1])<=NIP_HEIGHT) {contact=true;return null;}
                // Straight for the player, clamped to the leash about the breach.
                double dx=px-bx,dz=pz-bz,d=Math.hypot(dx,dz);
                double tx=px,tz=pz;
                if(d>LEASH) {tx=bx+dx/d*LEASH;tz=bz+dz/d*LEASH;}
                if(Math.hypot(tx-x,tz-z)<=.3) return null;
                if(stalled(x,z)) {over=true;return null;}
                return new TermiteWalk.Target(tx,who[1],tz);
            }
            // Milling: a spot within MILL_RADIUS of the breach, a new one every MILL_EVERY ticks or when it is reached or a wall stops it.
            boolean arrived=hasSpot&&Math.hypot(sx-x,sz-z)<=.3;
            boolean stuck=hasSpot&&!arrived&&stalled(x,z);
            boolean due=age-pickAge>=MILL_EVERY;
            if(stuck||due&&(!hasSpot||arrived)) pickSpot(x,y,random,ground);
            if(!hasSpot||Math.hypot(sx-x,sz-z)<=.3) return null;
            return new TermiteWalk.Target(sx,sy,sz);
        }

        private void pickSpot(double x,double y,RandomSource random,TermiteWalk.Ground ground) {
            pickAge=age;hasSpot=false;snapped=false;
            for(int attempt=0;attempt<TermiteWalk.READS_PER_LEG;attempt++) {
                double a=random.nextDouble()*Math.PI*2,r=1+random.nextDouble()*(MILL_RADIUS-1);
                double ex=bx+Math.cos(a)*r,ez=bz+Math.sin(a)*r;
                reads++;
                double ey=ground.surface(ex,ez,y);
                if(!Double.isNaN(ey)) {sx=ex;sy=ey;sz=ez;hasSpot=true;return;}
            }
        }
        /** Under {@link TermiteWalk#NO_PROGRESS_BLOCKS} in {@link #STALL_TICKS} since the last snapshot. The first call takes it. */
        private boolean stalled(double x,double z) {
            if(!snapped) {snapped=true;stallAge=age;snapX=x;snapZ=z;return false;}
            if(age-stallAge<STALL_TICKS) return false;
            double dx=x-snapX,dz=z-snapZ;
            boolean stuck=dx*dx+dz*dz<TermiteWalk.NO_PROGRESS_BLOCKS*TermiteWalk.NO_PROGRESS_BLOCKS;
            stallAge=age;snapX=x;snapZ=z;
            return stuck;
        }
    }
}
