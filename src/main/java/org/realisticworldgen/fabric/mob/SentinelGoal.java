package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

public class SentinelGoal extends Goal {
    public static final int SCAN_EVERY=20,FREE_AFTER=100,GIVE_UP=60,WATCH_CAPACITY=1,SPOKES=12,UP=3,DOWN=3,GAIN=0;
    /** The half-width of the box the lookout reads for animals, in blocks. */
    public static final double BOX=20;

    /** What the animal does with the goal's state: it draws its alarm pose while {@link #alarm} is on, and speaks. */
    public interface Sentry {
        void alarm(boolean on);
        /** The voice: the meerkat's bark, the hyrax's scream, the vicuna's whistle. */
        default void voice() {}
    }

    /** The per-species rules, stated once by the B card. {@code kind} is the claim kind of the watch (POST), {@code anchor} the
     *  colony's one cell (null when the animal has none yet), {@code eligible} who may stand watch (a fed adult; any adult out
     *  of its rest; the family leader), {@code look} the radius of the post search, {@code standable} the cells a sentinel can
     *  stand on, {@code shiftMin}/{@code shiftMax} and {@code rest} in ticks, {@code repick} the shift re-roll step (0: none),
     *  {@code lookout} the sentinel's perception or null, {@code callAt} the Mind fear that calls without the lookout (above 1:
     *  never), {@code alarmTicks} the pose, {@code settle} the ticks one threat is not called again and {@code nearer} the
     *  blocks it must come closer to be called sooner (0: never sooner). */
    public record Rules(byte kind,Function<Mob,BlockPos> anchor,Predicate<Mob> eligible,int look,BiPredicate<Mob,BlockPos> standable,
                        int shiftMin,int shiftMax,int repick,int rest,Senses.Perception lookout,float callAt,int alarmTicks,
                        int settle,double nearer) {
        public Rules {
            if(look<0||shiftMin<1||shiftMax<shiftMin||repick<0||rest<0||alarmTicks<0||settle<0||nearer<0)
                throw new IllegalArgumentException("sentinel rules out of range");
        }
    }

    // ---------------------------------------------------------------- the gates (pure)

    /** A countdown that is due once every {@code every} calls, first after {@code first}. A countdown and not
     *  {@code tickCount % N}: a goal that does not ask for every tick is ticked on alternate ticks, so on half of all animals a
     *  test of an even N never came true (R433). */
    public static final class Gate {
        private final int every;private int left;
        public Gate(int every,int first) {this.every=Math.max(1,every);this.left=Math.max(1,first);}
        public boolean due() {
            if(--left>0) return false;
            left=every;
            return true;
        }
    }

    /** The settle gate: whether the call about a threat may be made now, given when and how near it was last called. First
     *  call (no record) is always allowed; after that only once {@code settle} ticks have passed, or sooner when the threat has
     *  come {@code nearer} blocks nearer than at the last call ({@code nearer} 0 never calls sooner). */
    public static boolean settled(long lastAt,double lastDistance,long now,double distance,int settle,double nearer) {
        if(lastAt<0) return true;
        if(now-lastAt>=settle) return true;
        return nearer>0&&distance<=lastDistance-nearer;
    }

    /** LF2-G0. THE POST: the cell the sentinel walks to, or NULL when its {@link Rules#look} is 0 and it watches from where it stands (the giraffe,
     *  whose head is already above the grass and the trees: no summit is searched and no walk is made). Any other look searches. */
    public static BlockPos post(Rules rules,java.util.function.Supplier<BlockPos> search) {return rules.look()==0?null:search.get();}

    /** Whether the sentinel makes the call: the lookout noticed a threat, or the Mind's fear has reached {@code callAt}. */
    public static boolean shouldCall(boolean lookoutNoticed,float fear,float callAt) {return lookoutNoticed||fear>=callAt;}

    /** What the sentinel notices. With a lookout: the nearest of {@code candidates} that {@code threatening} accepts and the
     *  lookout perceives ({@link Senses#notices}); without one: the Mind's own last look ({@code mindThreat}, null when it has
     *  none), which is all a forager's perception sees. Null when nothing. */
    public static Entity look(Mob sentinel,Senses.Perception lookout,Entity mindThreat,Iterable<? extends Entity> candidates,
                              Predicate<Entity> threatening) {
        if(lookout==null) return mindThreat;
        Entity best=null;double bestSqr=Double.MAX_VALUE;
        for(var e:candidates) {
            if(e==sentinel||!e.isAlive()) continue;
            double d=sentinel.distanceToSqr(e);
            if(d>=bestSqr||!threatening.test(e)) continue;
            if(Senses.notices(sentinel,lookout,e,null)==Senses.Sense.NONE) continue;
            best=e;bestSqr=d;
        }
        return best;
    }

    // ---------------------------------------------------------------- the watch (pure over Claims)

    public static final class Watch {
        private final byte kind;private final UUID who;
        private final int shiftMin,shiftMax,repick,rest;
        private BlockPos held;private long shiftStart,shiftEnd,nextRepick,restUntil=-1;

        public Watch(UUID who,byte kind,int shiftMin,int shiftMax,int repick,int rest) {
            this.who=who;this.kind=kind;this.shiftMin=shiftMin;this.shiftMax=Math.max(shiftMin,shiftMax);this.repick=repick;this.rest=rest;
        }
        public boolean holds() {return held!=null;}
        public BlockPos anchor() {return held;}
        /** Whether this animal is still resting from its last shift. */
        public boolean resting(long now) {return now<restUntil;}
        public long shiftEnd() {return shiftEnd;}

        private long roll(RandomSource random) {return shiftMin+(shiftMax>shiftMin?random.nextInt(shiftMax-shiftMin+1):0);}

        /** Tries to take the colony's watch at {@code anchor}: false while resting, when it holds one already, or when another
         *  animal holds this anchor ({@link #WATCH_CAPACITY}). */
        public boolean offer(Spots.Claims claims,BlockPos anchor,long now,RandomSource random) {
            if(held!=null||resting(now)||anchor==null) return false;
            if(!claims.claim(anchor,kind,who,WATCH_CAPACITY,now)) return false;
            held=anchor;shiftStart=now;shiftEnd=now+roll(random);nextRepick=now+repick;
            return true;
        }
        /** Keeps the watch for one more scan. False when the shift is over (the post is released and the rest begins) or
         *  the claim was lost (it ran out unrefreshed). */
        public boolean hold(Spots.Claims claims,long now,RandomSource random) {
            if(held==null) return false;
            if(repick>0&&now>=nextRepick&&shiftMax>shiftMin) {
                nextRepick=now+repick;
                shiftEnd=shiftStart+roll(random);
            }
            if(now>=shiftEnd) {
                claims.release(held,kind,who);held=null;restUntil=now+rest;
                return false;
            }
            if(!claims.refresh(held,kind,who,now)) {held=null;return false;}
            return true;
        }
        /** Gives the post up without a rest (the goal was interrupted). */
        public void release(Spots.Claims claims) {
            if(held!=null) claims.release(held,kind,who);
            held=null;
        }
    }

    // ---------------------------------------------------------------- the world

    /** The watch claims of each level: their own store so that a watch is free {@link #FREE_AFTER} ticks after its last
     *  refresh (the shared per-level claims keep a holder for {@link Spots#CLAIM_TTL}). */
    private static final Map<Level,Spots.Claims> WATCHES=Collections.synchronizedMap(new WeakHashMap<>());
    static Spots.Claims watches(Level level) {return WATCHES.computeIfAbsent(level,l->new Spots.Claims(FREE_AFTER));}

    private final PathfinderMob mob;
    private final Rules rules;
    private final Sentry sentry;
    private final double speed;
    private final Watch watch;
    private final Gate gate;
    private final Gate scan=new Gate(SCAN_EVERY,SCAN_EVERY);
    /** The last call about each threat: when, and how far off. Small and bounded. */
    private record Call(long at,double distance) {}
    private final Map<Integer,Call> called=new LinkedHashMap<>();
    private BlockPos post;
    private int walked,alarmLeft,repath;
    private boolean finished;

    public SentinelGoal(PathfinderMob mob,Rules rules,double speed,Sentry sentry) {
        this.mob=mob;this.rules=rules;this.speed=speed;this.sentry=sentry;
        this.watch=new Watch(mob.getUUID(),rules.kind(),rules.shiftMin(),rules.shiftMax(),rules.repick(),rules.rest());
        this.gate=new Gate(SCAN_EVERY,1+Math.floorMod(mob.getUUID().hashCode(),SCAN_EVERY));
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public Watch watch() {return watch;}

    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public boolean canUse() {
        if(!gate.due()) return false;
        var mind=Mind.of(mob);
        if(mind==null||!mob.isAlive()||!rules.eligible().test(mob)) return false;
        long now=mob.level().getGameTime();
        if(watch.resting(now)) return false;
        var anchor=rules.anchor().apply(mob);
        if(anchor==null) return false;
        var level=mob.level();
        if(!watch.offer(watches(level),anchor,now,mob.getRandom())) return false;
        post=post(rules,()->LooseSpots.summit(mob.blockPosition(),rules.look(),SPOKES,UP,DOWN,GAIN,mob.getRandom(),c->rules.standable().test(mob,c),
                Spots.Claims.of(level),mob.getUUID(),now));
        return true;
    }
    @Override public boolean canContinueToUse() {return !finished&&watch.holds();}

    @Override public void start() {
        finished=false;walked=0;alarmLeft=0;repath=0;
    }
    @Override public void stop() {
        var level=mob.level();
        watch.release(watches(level));
        if(post!=null) Spots.Claims.of(level).release(post,LooseSpots.SUMMIT,mob.getUUID());
        post=null;
        if(alarmLeft>0) sentry.alarm(false);
        alarmLeft=0;
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(alarmLeft>0&&--alarmLeft==0) sentry.alarm(false);
        // To the post, then still. The walk is given up after GIVE_UP ticks and the animal watches where it stands.
        if(post!=null&&walked<GIVE_UP) {
            var target=Vec3.atBottomCenterOf(post);
            if(mob.position().distanceToSqr(target)>1.2) {
                walked++;
                if(--repath<=0||mob.getNavigation().isDone()) {repath=10;mob.getNavigation().moveTo(target.x,target.y,target.z,speed);}
            } else {walked=GIVE_UP;mob.getNavigation().stop();}
        }
        if(!scan.due()) return;
        long now=mob.level().getGameTime();
        var level=mob.level();
        if(!watch.hold(watches(level),now,mob.getRandom())||!rules.eligible().test(mob)) {finished=true;return;}
        if(post!=null) Spots.Claims.of(level).refresh(post,LooseSpots.SUMMIT,mob.getUUID(),now);
        lookOut(now);
    }

    /** One look out for the colony, on the scan gate: the players on the level's own list, one box of {@link #BOX} for
     *  animals, and the call when the lookout notices something (or the Mind is afraid enough). */
    private void lookOut(long now) {
        var mind=Mind.of(mob);
        if(mind==null) {finished=true;return;}
        Entity seen;
        if(rules.lookout()==null) seen=look(mob,null,mind.threat(),java.util.List.of(),e->false);
        else {
            var level=mob.level();
            var all=new java.util.ArrayList<Entity>(level.players());
            all.addAll(level.getEntities(mob,mob.getBoundingBox().inflate(BOX),e->e instanceof Mob&&e!=mob));
            seen=look(mob,rules.lookout(),mind.threat(),all,e->mind.threatening(mob,e));
        }
        if(!shouldCall(seen!=null,mind.fear(),rules.callAt())) return;
        Entity threat=seen!=null?seen:mind.threat();
        if(threat==null) return;
        double distance=mob.distanceTo(threat);
        if(!allow(threat,now,distance)) return;
        mind.told(threat,threat.position());
        mind.alarm(mob);
        alarmLeft=rules.alarmTicks();
        if(alarmLeft>0) sentry.alarm(true);
        sentry.voice();
        mob.getLookControl().setLookAt(threat,30,30);
    }

    /** The settle gate for one threat, with its small bounded memory. */
    private boolean allow(Entity threat,long now,double distance) {
        var last=called.get(threat.getId());
        if(!settled(last==null?-1:last.at(),last==null?0:last.distance(),now,distance,rules.settle(),rules.nearer())) return false;
        called.remove(threat.getId());
        called.put(threat.getId(),new Call(now,distance));
        while(called.size()>16) {Iterator<Integer> it=called.keySet().iterator();it.next();it.remove();}
        return true;
    }
}
