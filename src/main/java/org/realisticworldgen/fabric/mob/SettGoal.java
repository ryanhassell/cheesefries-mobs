package org.realisticworldgen.fabric.mob;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** MF-G0c (design/more-fauna/G0.md 3; RUN1 4.1, RUN2 4.2). The day of an animal that keeps a {@link Sett}: it goes in by the
 *  Mind's hours (and rain, for a meerkat), goes in at once on fright, sinks into its mouth, stays under, peeks, and comes up.
 *  Used by the badger (MF-B3) and the meerkat (MF-B8); each passes its own {@link Rules}.
 *
 *  <p>The pieces, so the rules are tested without a world:
 *  <ul>
 *  <li>{@link Rules}: the numbers and the claim kind and capacity the caller passes ({@code HIDE}, 2 for the badger and the
 *      meerkat). Nothing here names a {@code LooseSpots} constant.</li>
 *  <li>{@link Core}: the pure state machine (OUT, GOING, SINKING, UNDER, PEEK, RISING) and the {@code Burrower} amount,
 *      fed a {@link Mood} each tick and the schedule only on a {@link Rules#readEvery} gate.</li>
 *  <li>{@link #claimMouth}: the alarm dash and the calm walk both pick their mouth through
 *      {@link LooseSpots#pickClaimed} with the caller's kind and capacity.</li>
 *  <li>{@link #pushable} and {@link #invulnerable}: the crab's hidden rules ({@code Crab.java:177,179}) as pure functions the
 *      animal's own {@code isPushable} and {@code isInvulnerableTo} call.</li>
 *  <li>{@link Hooks}: the species' winter stay, the dig at emerging and the join look.</li>
 *  </ul>
 *  Nothing is dug and no block is written: the sink is the {@link MobBehaviour.Burrower} amount the client draws. */
public class SettGoal extends Goal {
    /** The animal's sett: null until it has one. */
    public interface Home {
        Sett.Site sett();
        void setSett(Sett.Site site);
    }

    /** What the species adds. All default to nothing. */
    public interface Hooks {
        /** An extra reason to stay under (the badger's winter night with snow on the mouth). Read on the schedule gate. */
        default boolean stay(PathfinderMob mob) {return false;}
        /** It has come fully up (the badger's dig at the mouth starts here). */
        default void emerged(PathfinderMob mob) {}
        /** The join look: an animal with no sett looks for its group's (at most every {@link Rules#joinEvery} ticks). Null: none. */
        default Sett.Site join(PathfinderMob mob) {return null;}
    }

    /** What a tick of the mind says: the fear, and whether its own kind told it of a threat within {@link Rules#toldTicks}. */
    public record Mood(float fear,boolean told) {}

    public enum Phase {OUT,GOING,SINKING,UNDER,PEEK,RISING}

    // ---------------------------------------------------------------- the rules

    /** The caller's numbers. Defaults are RUN2 4.2's (the meerkat's); the badger sets its own rise and sink. */
    public static final class Rules {
        /** The claim on a mouth cell: the caller's kind and capacity. */
        public final byte kind;
        public final int capacity;
        /** Under on fear at least this, or told within {@link #toldTicks}; out again only once fear is below {@link #fearOut}. */
        public float fearIn=.6F,fearOut=.25F;
        public int toldTicks=40;
        /** Ticks to sink on fright, to sink calmly (dusk, dawn), and to rise. */
        public int sinkTicks=6,calmSinkTicks=6,riseTicks=20;
        /** Under at least this long after a fright. */
        public int minUnder=100;
        /** After a fright it rises to {@link #peekAt} and holds {@link #peekMin} to {@link #peekMax} ticks before coming out. */
        public int peekMin=40,peekMax=80;
        public float peekAt=.6F;
        /** Whether rain keeps it under (the meerkat), and how often the clock and weather are read, ticks. */
        public boolean underInRain=false;
        public int readEvery=20;
        /** How often the join look may run, ticks. */
        public int joinEvery=100;
        /** Speeds: a calm walk to the mouth and the alarm dash. */
        public double walkSpeed=1.0,dashSpeed=1.4;
        /** How often a claim on the mouth is refreshed while under (claims last {@link Spots#CLAIM_TTL}). */
        public int refreshEvery=100;

        public Rules(byte kind,int capacity) {this.kind=kind;this.capacity=capacity;}
        public Rules fear(float in,float out,int toldTicks) {fearIn=in;fearOut=out;this.toldTicks=toldTicks;return this;}
        public Rules sink(int dash,int calm,int rise) {sinkTicks=dash;calmSinkTicks=calm;riseTicks=rise;return this;}
        public Rules peek(int min,int max,float at) {peekMin=min;peekMax=max;peekAt=at;return this;}
        public Rules minUnder(int ticks) {minUnder=ticks;return this;}
        public Rules rain(boolean under) {underInRain=under;return this;}
        public Rules speeds(double walk,double dash) {walkSpeed=walk;dashSpeed=dash;return this;}

        /** Whether the SCHEDULE keeps it under: the hours say it should be resting ({@code awake} under .5, from
         *  {@code Mind.awake}), or it is raining and this animal stays in for rain, or the species has a reason to stay. */
        public boolean under(double awake,boolean raining,boolean stay) {
            return stay||awake<.5||(underInRain&&raining);
        }
    }

    // ---------------------------------------------------------------- the pure core

    /** The state machine. One per animal. */
    public static final class Core {
        private final Rules rules;
        private final RandomSource random;
        private Phase phase=Phase.OUT;
        private float amount;
        private boolean frightened,scheduleUnder,emerged;
        private int underTicks,peekLeft;
        private long lastRead,nextJoin;
        private int reads;

        public Core(Rules rules,RandomSource random) {this.rules=rules;this.random=random;}

        public Phase phase() {return phase;}
        /** 0 up, 1 fully under: what {@code Burrower.setBurrowing} takes. */
        public float amount() {return amount;}
        public boolean frightened() {return frightened;}
        /** How often the schedule supplier has been asked (the 20-tick gate's witness). */
        public int reads() {return reads;}
        public int underTicks() {return underTicks;}
        /** Whether it is down far enough to count as hidden (the crab's {@code burrowed() >= .99}). */
        public boolean hidden() {return amount>=.99F;}
        /** True once after it has come fully up. */
        public boolean takeEmerged() {boolean e=emerged;emerged=false;return e;}

        private void read(long now,BooleanSupplier schedule) {
            if(reads>0&&now-lastRead<rules.readEvery) return;
            scheduleUnder=schedule.getAsBoolean();
            lastRead=now;reads++;
        }
        private boolean scared(Mood mood) {return mood.fear()>=rules.fearIn||mood.told();}
        private boolean calm(Mood mood) {return mood.fear()<rules.fearOut&&!mood.told();}

        /** Out and idle: whether it wants to go in now (fright first, then the schedule). Reads the schedule on its gate only. */
        public boolean wantsIn(long now,Mood mood,BooleanSupplier schedule) {
            if(phase!=Phase.OUT) return false;
            read(now,schedule);
            if(scared(mood)) {frightened=true;return true;}
            if(scheduleUnder) {frightened=false;return true;}
            return false;
        }
        /** The goal has a mouth and is walking to it. */
        public void go() {if(phase==Phase.OUT) phase=Phase.GOING;}
        /** The walk failed (no way to the mouth): back to out. */
        public void abort() {
            if(phase==Phase.GOING) phase=Phase.OUT;
        }

        /** One tick after {@link #go}. {@code atMouth}: it stands at its mouth. */
        public void tick(long now,Mood mood,boolean atMouth,BooleanSupplier schedule) {
            read(now,schedule);
            boolean scared=scared(mood);
            switch(phase) {
                case OUT -> {}
                case GOING -> {
                    if(scared) frightened=true;
                    if(atMouth) phase=Phase.SINKING;
                }
                case SINKING -> {
                    if(scared) frightened=true;
                    amount=Math.min(1F,amount+1F/Math.max(1,frightened?rules.sinkTicks:rules.calmSinkTicks));
                    if(amount>=1F) {phase=Phase.UNDER;underTicks=0;}
                }
                case UNDER -> {
                    underTicks++;
                    if(scared) {frightened=true;underTicks=0;}
                    boolean floor=!frightened||underTicks>=rules.minUnder;
                    if(!scheduleUnder&&calm(mood)&&floor) {
                        if(frightened) {
                            phase=Phase.PEEK;
                            peekLeft=rules.peekMin+(rules.peekMax>rules.peekMin?random.nextInt(rules.peekMax-rules.peekMin+1):0);
                        } else phase=Phase.RISING;
                    }
                }
                case PEEK -> {
                    if(scared||scheduleUnder) {if(scared) frightened=true;phase=Phase.SINKING;break;}
                    if(amount>rules.peekAt) amount=Math.max(rules.peekAt,amount-1F/Math.max(1,rules.riseTicks));
                    else if(--peekLeft<=0&&calm(mood)) {phase=Phase.RISING;frightened=false;}
                }
                case RISING -> {
                    if(scared) {frightened=true;phase=Phase.SINKING;break;}
                    if(scheduleUnder) {frightened=false;phase=Phase.SINKING;break;}
                    amount=Math.max(0F,amount-1F/Math.max(1,rules.riseTicks));
                    if(amount<=0F) {phase=Phase.OUT;emerged=true;frightened=false;}
                }
            }
        }
        /** Forgets the walk and the sink (the goal was stopped from outside). */
        public void reset() {phase=Phase.OUT;amount=0;frightened=false;underTicks=0;}

        /** Whether the join look may run now: at most once per {@link Rules#joinEvery} ticks. */
        public boolean joinDue(long now) {
            if(now<nextJoin) return false;
            nextJoin=now+rules.joinEvery;
            return true;
        }
    }

    // ---------------------------------------------------------------- the pure helpers

    /** The crab's hidden rules, as the animal's {@code isPushable}: over half sunk it is not pushed. */
    public static boolean pushable(float burrowed) {return burrowed<.5F;}
    /** And its {@code isInvulnerableTo}: fully under, only a creative player can hurt it. */
    public static boolean invulnerable(float burrowed,boolean creativeSource) {return burrowed>=.99F&&!creativeSource;}

    /** The mouth to go under at: one standing cell of the site through {@link LooseSpots#pickClaimed} with the caller's kind
     *  and capacity, scored by distance ({@code dash}: nearly the nearest; calm: the loose softmax). Null when every mouth is full. */
    public static Sett.Mouth claimMouth(Rules rules,Sett.Site site,Spots.Claims claims,UUID who,Vec3 from,boolean dash,
                                        RandomSource random,long now) {
        return claimMouth(rules,site,claims,who,from,dash,random,now,m->true);
    }
    private static Sett.Mouth claimMouth(Rules rules,Sett.Site site,Spots.Claims claims,UUID who,Vec3 from,boolean dash,
                                         RandomSource random,long now,Predicate<Sett.Mouth> open) {
        var cells=site.cells();
        cells.removeIf(c->!open.test(site.at(c)));
        if(cells.isEmpty())return null;
        double temp=dash?1.0:LooseSpots.NEAR_TEMP;
        var cell=LooseSpots.pickClaimed(random,cells,claims,rules.kind,rules.capacity,who,
                c->-Math.hypot(c.getX()+.5-from.x,c.getZ()+.5-from.z),temp,now);
        return cell==null?null:site.at(cell);
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Rules rules;
    private final Hooks hooks;
    private final Core core;
    private Sett.Mouth mouth;
    private Spots.Approach approach;
    private long nextRefresh;

    public SettGoal(PathfinderMob mob,Rules rules,Hooks hooks) {
        this.mob=mob;this.rules=rules;this.hooks=hooks==null?new Hooks() {}:hooks;
        this.core=new Core(rules,mob.getRandom());
        setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP));
    }
    public Core core() {return core;}
    public Sett.Mouth mouth() {return mouth;}

    private Mood mood() {
        var mind=Mind.of(mob);
        return mind==null?new Mood(0,false):new Mood(mind.fear(),mind.toldWithin(rules.toldTicks));
    }
    private boolean schedule() {
        var mind=Mind.of(mob);
        double awake=mind==null?1:mind.awake(mob);
        return rules.under(awake,mob.level().isRainingAt(mob.blockPosition()),hooks.stay(mob));
    }

    @Override public boolean canUse() {
        if(!(mob.level() instanceof ServerLevel level)||!(mob instanceof Home home)||!(mob instanceof MobBehaviour.Burrower)) return false;
        if(core.phase()!=Phase.OUT||mob.getTarget()!=null||mob.isInWater()) return false;
        long now=level.getGameTime();
        if(home.sett()==null) {
            if(core.joinDue(now)) {var found=hooks.join(mob);if(found!=null) home.setSett(found);}
            if(home.sett()==null) return false;
        }
        if(!core.wantsIn(now,mood(),this::schedule)) return false;
        var picked=claimMouth(rules,home.sett(),Spots.Claims.of(level),mob.getUUID(),mob.position(),core.frightened(),
                mob.getRandom(),now,this::open);
        if(picked==null) return false;
        mouth=picked;
        var env=new Spots.LevelEnv(level);
        var point=Spots.jitter(env,mouth.cell().below(),mob.getRandom(),LooseSpots.POINT_R);
        // The standing surface may be on another floor from the start of the approach.
        approach=Spots.approach(mob,point,core.frightened()?rules.dashSpeed:rules.walkSpeed);
        core.go();
        return true;
    }
    private boolean open(Sett.Mouth entrance) {
        var level=mob.level();
        var cell=entrance.cell();
        return level.hasChunkAt(entrance.solid())&&level.hasChunkAt(cell)
                &&((MobBehaviour.Burrower)mob).canBurrowInto(level.getBlockState(entrance.solid()))
                &&level.getFluidState(cell).isEmpty()&&level.getBlockState(cell).getCollisionShape(level,cell).isEmpty();
    }
    @Override public boolean canContinueToUse() {
        return core.phase()!=Phase.OUT&&mob.isAlive()&&mouth!=null&&mob instanceof Home home
                &&home.sett()!=null&&home.sett().mouths().contains(mouth)
                &&(core.phase()==Phase.GOING||Spots.arrived(mob,approach.target(),Spots.NEAR))
                &&open(mouth);
    }
    @Override public boolean isInterruptable() {return core.phase()==Phase.GOING;}
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        if(!(mob.level() instanceof ServerLevel level)) return;
        if(!canContinueToUse()) {stop();return;}
        long now=level.getGameTime();
        boolean at=core.phase()!=Phase.GOING;
        if(!at&&approach!=null) {
            var state=approach.tick();
            if(state==Spots.State.GAVE_UP) {release(level);core.abort();return;}
            at=state==Spots.State.ARRIVED;
        }
        core.tick(now,mood(),at,this::schedule);
        if(core.phase()!=Phase.GOING&&core.phase()!=Phase.OUT) mob.getNavigation().stop();
        if(mob instanceof MobBehaviour.Burrower burrower) burrower.setBurrowing(core.amount());
        if(mouth!=null&&core.amount()>0&&now>=nextRefresh) {
            Spots.Claims.of(level).claim(mouth.cell(),rules.kind,mob.getUUID(),rules.capacity,now);
            nextRefresh=now+rules.refreshEvery;
        }
        if(core.takeEmerged()) hooks.emerged(mob);
    }
    @Override public void stop() {
        if(core.phase()==Phase.GOING)mob.getNavigation().stop();
        if(mob.level() instanceof ServerLevel level) release(level);
        if(mob instanceof MobBehaviour.Burrower burrower) burrower.setBurrowing(0);
        core.reset();approach=null;
    }
    private void release(ServerLevel level) {
        if(mouth!=null) Spots.Claims.of(level).release(mouth.cell(),rules.kind,mob.getUUID());
        mouth=null;
    }
}
