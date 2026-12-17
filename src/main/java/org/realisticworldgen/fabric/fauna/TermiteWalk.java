package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;

/** TM-M1, TERMITE-OVERHAUL 3A.3. THE WALK OF A TERMITE BODY, PURE: what a body does between the nest's mouth and the mouth again,
 *  over plain numbers, so the entity and a test run one set of rules. The entity feeds {@link Plan#tick} its position each tick and
 *  steers to the {@link Target} it answers; a test feeds it a position it moves itself. Nothing here reads a level: the ground is a
 *  {@link Ground} the caller supplies, and a counted one in a test.
 *
 *  <ul>
 *  <li>WHEN: {@link #mayForage} (the hours table). The weather is the caller's: it asks the hour and the rain at the body, and
 *      {@link Plan#goHome} sends it.</li>
 *  <li>HOW FAR: {@link #FORAGE} from the mouth, in legs of at most {@link #LEG_MAX}, so a body never strays out of sight of its nest.</li>
 *  <li>WHAT: one sortie of {@link #SORTIE_MIN} to {@link #SORTIE_MAX} ticks: up to {@link #MAX_LEGS} legs, a pause of
 *      {@link #PAUSE_MIN} to {@link #PAUSE_MAX} ticks with the head down at the end of each, then home to the mouth, whatever
 *      leg it was on. The time is the rule, not the count, because they are slow.</li>
 *  <li>NEVER ONE BLOCK: no target is shared. Each body takes its own {@link #SECTOR} (offset by a hash of its id) and draws a fresh
 *      angle and length each leg; no goal names a spot. The mouth is the one stated exception: it is a hive's entrance.</li>
 *  <li>CHEAP: a leg reads the ground at most {@link #READS_PER_LEG} times; water, a drop over {@link #MAX_DROP}, a wall or an end on
 *      the mound's family refuses an end. Under {@link #NO_PROGRESS_BLOCKS} in {@link #NO_PROGRESS_TICKS}: a new leg. Under it in
 *      {@link #HOME_STALL_TICKS} on the way home: it digs in where it stands.</li>
 *  </ul> */
public final class TermiteWalk {
    private TermiteWalk() {}

    /** The farthest a body goes from its mouth, blocks; and the longest and the shortest leg. */
    public static final double FORAGE=12,LEG_MAX=6,LEG_MIN=2;
    public static final int MAX_LEGS=4;
    /** A sortie's length range, ticks, and the pause with the head down at the end of a leg. */
    public static final int SORTIE_MIN=600,SORTIE_MAX=1200,PAUSE_MIN=20,PAUSE_MAX=60;
    /** The width, in degrees, of the sector one body keeps to. */
    public static final double SECTOR=120;
    /** How close (horizontal) ends a leg, how close to the mouth's centre ends the walk home, and how far in height still counts. */
    public static final double LEG_ARRIVE=.4,HOME_ARRIVE=.6,HOME_HEIGHT=3.5;
    /** The jitter of the target round the mouth's centre. */
    public static final double MOUTH_JITTER=.4;
    /** At most this many ground reads when a leg is chosen. */
    public static final int READS_PER_LEG=3;
    /** The deepest drop an end may stand over: 3 does no fall damage (safe fall distance), 2 keeps a margin. */
    public static final int MAX_DROP=2;
    /** No progress: fewer than this many blocks in this many ticks. About 1.9 blocks are expected in 60 ticks at {@link #SPEED}. */
    public static final double NO_PROGRESS_BLOCKS=.5;
    public static final int NO_PROGRESS_TICKS=60,HOME_STALL_TICKS=100;
    /** The hard life limit of a body, ticks, and the cadence of its slow checks. */
    public static final int LIFE=2400,CHECK=20;
    /** After an arrival the nest's next release moves this far on (the hive's {@code MIN_OCCUPATION_TICKS_NECTARLESS}). */
    public static final int NEST_REST=600;
    /** The ground speed the arithmetic gives, blocks a tick (MOVEMENT_SPEED .12): measured by the walk test, which fixes
     *  {@link #NO_PROGRESS_BLOCKS} by it. The pure simulations walk at this. */
    public static final double SPEED=.031;
    /** How near a player keeps a body out, and how far it stays out when none is near. */
    public static final double PLAYER_NEAR=48;

    /** WHEN (pure): the hour from {@code getDefaultClockTime() % 24000}. 23000 to 5000 yes (cool morning), 5000 to 7000 no (noon
     *  heat), 7000 to 14000 yes (afternoon through dusk), 14000 to 23000 no (deep night). Rain or snow over the nest: no. */
    public static boolean mayForage(long clockTime,boolean precipitating) {
        if(precipitating) return false;
        return hourOpen(clockTime);
    }
    public static boolean hourOpen(long clockTime) {
        long t=Math.floorMod(clockTime,24000L);
        return t>=23000||t<5000||t>=7000&&t<14000;
    }

    /** What the ground is at an end: the height a body stands at, or NaN to refuse (water, a drop over {@link #MAX_DROP}, a wall,
     *  the mound's family). Counted by whoever supplies it. {@code fromY} is the body's own height. */
    @FunctionalInterface public interface Ground {
        double surface(double x,double z,double fromY);
    }
    /** A point a body steers to. */
    public record Target(double x,double y,double z) {}

    /** The centre of a body's sector, radians, from a hash of its id. */
    public static double sectorCentre(long hash) {
        return ((hash>>>11)&0xFFFFL)/65536.0*Math.PI*2;
    }

    /** One body's sortie. The body is a controller: {@link #tick} answers where to steer, or null to stand. */
    public static final class Plan {
        public enum Phase {OUT,PAUSE,HOME,GONE}
        private final double mouthX,mouthY,mouthZ;
        private final long hash;
        private final double centre;
        private final int sortieEnd;
        private Phase phase=Phase.OUT;
        private boolean hasTarget,arrived;
        private double tx,ty,tz;
        private int age,legs,pauseLeft,wait,snapAge;
        private double snapX,snapZ;
        private boolean snapped;
        /** Ground reads made when the last leg was chosen, and in all (for the tests). */
        private int lastReads,totalReads,picks,stalls;

        /** {@code mouth*} is the centre of the nest's open face; the target home is that with up to {@link #MOUTH_JITTER}. */
        public Plan(double mouthX,double mouthY,double mouthZ,long hash,RandomSource random) {
            double a=random.nextDouble()*Math.PI*2,r=random.nextDouble()*MOUTH_JITTER;
            this.mouthX=mouthX+Math.cos(a)*r;this.mouthY=mouthY;this.mouthZ=mouthZ+Math.sin(a)*r;
            this.hash=hash;
            this.centre=sectorCentre(hash);
            this.sortieEnd=SORTIE_MIN+random.nextInt(SORTIE_MAX-SORTIE_MIN+1);
        }

        public Phase phase() {return phase;}
        /** The head is down: a pause at the end of a leg. */
        public boolean feeding() {return phase==Phase.PAUSE;}
        public boolean gone() {return phase==Phase.GONE;}
        /** Gone because it reached the mouth (the nest rests); false when it dug in where it stood. */
        public boolean arrived() {return arrived;}
        public int age() {return age;}
        public int legs() {return legs;}
        public int lastReads() {return lastReads;}
        public int totalReads() {return totalReads;}
        public int picks() {return picks;}
        /** How many times the no-progress rule fired (a new leg, or a dig-in). */
        public int stalls() {return stalls;}
        public double sector() {return centre;}
        public Target mouth() {return new Target(mouthX,mouthY,mouthZ);}
        public Target target() {return hasTarget?new Target(tx,ty,tz):null;}

        /** The weather, the hour, the player leaving: head for the mouth now, whatever leg it was on. */
        public void goHome() {
            if(phase==Phase.GONE||phase==Phase.HOME) return;
            phase=Phase.HOME;hasTarget=false;snapped=false;
        }

        /** One tick. {@code x,y,z} is where the body is. Returns where to steer, or null to stand. */
        public Target tick(double x,double y,double z,Ground ground,RandomSource random) {
            if(phase==Phase.GONE) return null;
            age++;
            switch(phase) {
                case PAUSE -> {
                    if(--pauseLeft<=0) phase=Phase.OUT;
                    return null;
                }
                case HOME -> {return home(x,y,z);}
                default -> {return out(x,y,z,ground,random);}
            }
        }

        private Target home(double x,double y,double z) {
            double dx=mouthX-x,dz=mouthZ-z;
            if(dx*dx+dz*dz<=HOME_ARRIVE*HOME_ARRIVE&&Math.abs(mouthY-y)<=HOME_HEIGHT) {
                phase=Phase.GONE;arrived=true;return null;
            }
            if(stalled(x,z,HOME_STALL_TICKS)) {phase=Phase.GONE;arrived=false;return null;}
            return new Target(mouthX,mouthY,mouthZ);
        }

        private Target out(double x,double y,double z,Ground ground,RandomSource random) {
            if(age>=sortieEnd||legs>=MAX_LEGS&&!hasTarget) {goHome();return home(x,y,z);}
            if(wait>0) {wait--;return null;}
            if(hasTarget) {
                double dx=tx-x,dz=tz-z;
                if(dx*dx+dz*dz<=LEG_ARRIVE*LEG_ARRIVE) {
                    hasTarget=false;snapped=false;
                    phase=Phase.PAUSE;pauseLeft=PAUSE_MIN+random.nextInt(PAUSE_MAX-PAUSE_MIN+1);
                    return null;
                }
                if(stalled(x,z,NO_PROGRESS_TICKS)) {hasTarget=false;snapped=false;return null;}
                return new Target(tx,ty,tz);
            }
            var leg=pick(x,y,z,ground,random);
            legs++;
            if(leg==null) {wait=10;return null;}
            tx=leg.x;ty=leg.y;tz=leg.z;hasTarget=true;snapped=false;
            return leg;
        }

        /** Under {@link #NO_PROGRESS_BLOCKS} in {@code ticks} since the last snapshot. The first call takes the snapshot. */
        private boolean stalled(double x,double z,int ticks) {
            if(!snapped) {snapped=true;snapAge=age;snapX=x;snapZ=z;return false;}
            if(age-snapAge<ticks) return false;
            double dx=x-snapX,dz=z-snapZ;
            boolean stuck=dx*dx+dz*dz<NO_PROGRESS_BLOCKS*NO_PROGRESS_BLOCKS;
            snapAge=age;snapX=x;snapZ=z;
            if(stuck) stalls++;
            return stuck;
        }

        /** Chooses the next leg's end: at most {@link #READS_PER_LEG} ground reads, none for an end past {@link #FORAGE}. */
        private Target pick(double x,double y,double z,Ground ground,RandomSource random) {
            picks++;
            int reads=0;
            for(int attempt=0;attempt<READS_PER_LEG;attempt++) {
                double angle=centre+(random.nextDouble()-.5)*Math.toRadians(SECTOR);
                double len=LEG_MIN+random.nextDouble()*(LEG_MAX-LEG_MIN);
                double ex=x+Math.cos(angle)*len,ez=z+Math.sin(angle)*len;
                if(outside(ex,ez)) {
                    // Past the ring: head back across it instead, so a body at the edge still has somewhere to go.
                    double home=Math.atan2(mouthZ-z,mouthX-x)+(random.nextDouble()-.5)*Math.toRadians(SECTOR);
                    ex=x+Math.cos(home)*len;ez=z+Math.sin(home)*len;
                    if(outside(ex,ez)) continue;
                }
                reads++;totalReads++;
                double ey=ground.surface(ex,ez,y);
                if(!Double.isNaN(ey)) {lastReads=reads;return new Target(ex,ey,ez);}
            }
            lastReads=reads;
            return null;
        }
        private boolean outside(double ex,double ez) {
            double dx=ex-mouthX,dz=ez-mouthZ;
            return dx*dx+dz*dz>FORAGE*FORAGE;
        }
    }
}
