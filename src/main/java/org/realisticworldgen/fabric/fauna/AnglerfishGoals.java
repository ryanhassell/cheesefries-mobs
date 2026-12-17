package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.ShoalMember;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.Tell;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;

/** MORE FAUNA MF-B15 (design/more-fauna/anglerfish.md 5). The anglerfish's goals, with the one {@link Lure} state they share.
 *
 *  <ol>
 *  <li>{@link BandGoal}: keeps the fish in the dark water, read every 20 ticks.</li>
 *  <li>{@link LureGoal} (the signature): the one 8 by 6 by 8 box round the bulb every 20 ticks. A player within 4 puts the lure out;
 *      up to 3 wild prey are nudged toward the bulb; a prey within 1.5 of the bulb is tempted and the tell begins.</li>
 *  <li>{@link AmbushSnap}: BF-G1's {@link Tell} must have run {@link AnglerfishRules#TELL} ticks before the gulp, then
 *      {@link SnapPreyGoal}'s lunge and take; the rest after a meal is the fish's satiety.</li>
 *  <li>{@link DriftGoal}: holds the post ({@link Hover}), and moves to a new one after a spell without prey or when sated.</li>
 *  <li>vanilla {@code PanicGoal} on being hurt (added by the entity); the lure goes dark while it panics.</li>
 *  </ol>
 *  The goals read and write {@link Lure} and nothing else of the fish, so a test drives each with hooks overridden. */
public final class AnglerfishGoals {
    private AnglerfishGoals() {}

    /** The state the goals share: the tell, the tempted prey, the clocks. Pure, no entity. All clocks are level game time. */
    public static final class Lure {
        public final Tell tell=new Tell(AnglerfishRules.TELL);
        /** The prey held in the tempt state, or null. */
        public LivingEntity tempted;
        /** The prey being nudged until {@link #nudgeUntil}. */
        public final List<LivingEntity> nudged=new ArrayList<>();
        public long nudgeUntil;
        /** The lure is out until this tick (a startle or a panic). */
        public long darkUntil;
        /** No scan for prey and no nudge before this tick (a meal). */
        public long satedUntil;
        /** The last tick a prey was in the box or eaten. */
        public long lastPrey;
        /** The next scan, 0 until the first (it is staggered from the fish's own random). */
        public long nextScan;
        /** The point the fish backs off to after a startle, null when none. */
        public Vec3 backTo;
        /** The post it holds. */
        public Vec3 post;
        /** True while the gulp's lunge runs, and the tick of the last gulp (-1 none). */
        public boolean lunging;
        public long gulpedAt=-1;
        /** The meal (its {@link #gulpedAt}) that the sated fish has already moved to a new post for: one new post per meal. */
        public long mealDrifted=-1;
        /** Scans made (a test reads it). */
        public int scans;

        public boolean dark(long now) {return now<darkUntil;}
        public boolean sated(long now) {return AnglerfishRules.sated(now,satedUntil);}
        /** A prey leaves the tempt state: the tell drops. */
        public void untempt() {tempted=null;tell.cancel();}
        /** A prey is tempted: the tell begins (it goes on when the same prey is already held). */
        public void tempt(LivingEntity prey) {
            if(tempted!=prey) {tell.cancel();tempted=prey;}
            tell.begin();
        }
        /** The startle: the lure out for {@code ticks}, the fish backs off to {@code to}, nothing is tempted or nudged. */
        public void startle(long now,int ticks,Vec3 to) {
            darkUntil=Math.max(darkUntil,now+ticks);
            backTo=to;
            post=to;   // the light comes back where the fish backed off to ("a little further off"), not at the old post
            untempt();
            nudged.clear();
        }
        /** Whether a new post is due at {@code now} ({@link AnglerfishRules#driftDue}): once per meal while sated, else the idle clock. */
        public boolean postDue(long now,long idle) {
            return AnglerfishRules.driftDue(sated(now),gulpedAt!=mealDrifted,now,lastPrey,idle);
        }
        /** A new post was looked for at {@code now}: this meal is acted on and the idle clock restarts. */
        public void postTaken(long now) {mealDrifted=gulpedAt;lastPrey=now;}
        /** A meal: the satiety, the clocks, nothing tempted. */
        public void ate(long now,int satedTicks) {
            satedUntil=now+satedTicks;lastPrey=now;gulpedAt=now;
            untempt();nudged.clear();
        }
    }

    // ---------------------------------------------------------------- 1 the band

    /** Keeps the fish in the dark water. Off for a fish let out of a bucket. */
    static final class BandGoal extends Goal {
        private final Anglerfish fish;
        BandGoal(Anglerfish fish) {this.fish=fish;setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            return !fish.fromBucket()&&fish.isInWater()&&fish.haveColumn()
                    &&AnglerfishRules.needsCorrection(fish.getY(),fish.surfaceTop(),fish.bedTop());
        }
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public void tick() {
            double y=AnglerfishRules.clampToBand(fish.getY(),fish.surfaceTop(),fish.bedTop());
            // the post moves into the band with the fish
            fish.lure().post=new Vec3(fish.getX(),y,fish.getZ());
            fish.setDeltaMovement(Hover.steer(fish.position(),fish.getDeltaMovement(),fish.lure().post,Hover.GAIN,AnglerfishRules.DRIFT_SPEED*2));
        }
    }

    // ---------------------------------------------------------------- 2 the lure

    /** THE SIGNATURE. No flags: it senses and keeps the state, and the movers (band, gulp, drift) move the fish. */
    public static class LureGoal extends Goal {
        protected final PathfinderMob mob;
        protected final Lure lure;

        public LureGoal(PathfinderMob mob,Lure lure) {this.mob=mob;this.lure=lure;}

        // ---- hooks (a test overrides these; the world uses the defaults)
        protected boolean serverSide() {return !mob.level().isClientSide();}
        protected long now() {return mob.level().getGameTime();}
        protected RandomSource random() {return mob.getRandom();}
        protected Vec3 mobPos() {return mob.position();}
        protected Vec3 bulb() {return mob instanceof Anglerfish a?a.bulb():mob.position();}
        protected boolean fromBucket() {return mob instanceof Anglerfish a&&a.fromBucket();}
        /** The ONLY entity query: what is in the lure box. */
        protected List<LivingEntity> inBox(AABB box) {
            return mob.level().getEntitiesOfClass(LivingEntity.class,box,e->e!=mob&&e.isAlive()&&!e.isPassenger());
        }
        /** The registry id of an entity's type. */
        protected String typeId(net.minecraft.world.entity.Entity e) {return FoodWeb.id(e);}
        protected double scaleOf(LivingEntity e) {return e.getScale();}
        /** Whether this is something the fish eats: wild (not kept, not a bucket fish, not named, leashed or owned), listed for the
         *  anglerfish, known to the table, fitting its mouth, edible, and never a player. */
        protected boolean eats(LivingEntity e) {
            String me=typeId(mob),it=typeId(e);
            return !isPlayer(e)&&FoodWeb.eats(me,it)&&FoodWeb.known(it)&&FoodWeb.fits(me,it,scaleOf(e))&&FoodWeb.edible(e)
                    &&WildPrey.ok(e)&&!FoodWeb.kept(e);
        }
        protected boolean isPlayer(LivingEntity e) {return e instanceof Player;}
        protected boolean isSpectator(LivingEntity e) {return e instanceof Player p&&p.isSpectator();}
        protected double distanceToBulb(LivingEntity e) {return Math.sqrt(e.distanceToSqr(bulb()));}
        protected boolean startlesYou(LivingEntity e) {
            return AnglerfishRules.startles(isPlayer(e),isSpectator(e),distanceToBulb(e),fromBucket());
        }
        protected boolean alive(LivingEntity e) {return e.isAlive();}
        protected Vec3 positionOf(LivingEntity e) {return e.position().add(0,e.getBbHeight()*.5,0);}
        protected void push(LivingEntity e,Vec3 by) {e.setDeltaMovement(e.getDeltaMovement().add(by));}

        @Override public boolean canUse() {return serverSide()&&mob.isInWater();}
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}

        @Override public void tick() {
            long now=now();
            if(lure.tell.winding()) lure.tell.tick();
            if(lure.nextScan==0) lure.nextScan=now+1+random().nextInt(AnglerfishRules.SCAN_EVERY);
            if(now>=lure.nextScan) {lure.nextScan=now+AnglerfishRules.SCAN_EVERY;scan(now);}
            follow(now);
        }

        /** The one box, once per scan. */
        public void scan(long now) {
            lure.scans++;
            Vec3 bulb=bulb();
            var seen=inBox(AnglerfishRules.lureBox(bulb));
            for(var e:seen) {
                if(!startlesYou(e)) continue;
                if(!lure.dark(now)) {
                    Vec3 away=mobPos().subtract(positionOf(e));
                    Vec3 flat=new Vec3(away.x,0,away.z);
                    Vec3 dir=flat.lengthSqr()<1e-6?new Vec3(1,0,0):flat.normalize();
                    lure.startle(now,AnglerfishRules.darkFor(random()),mobPos().add(dir.scale(AnglerfishRules.backOff(random()))));
                }
                return;
            }
            if(!AnglerfishRules.mayHunt(now,lure.satedUntil)) {lure.nudged.clear();lure.untempt();return;}
            var prey=new ArrayList<LivingEntity>();
            var positions=new ArrayList<Vec3>();
            for(var e:seen) if(eats(e)) {prey.add(e);positions.add(positionOf(e));}
            if(!prey.isEmpty()) lure.lastPrey=now;
            lure.nudged.clear();
            for(int i:AnglerfishRules.nudged(bulb,positions)) lure.nudged.add(prey.get(i));
            lure.nudgeUntil=now+AnglerfishRules.NUDGE_TICKS;
        }

        /** Every tick, with no query: the nudged prey drift in, and one that comes within the tempt range begins the tell. */
        void follow(long now) {
            if(lure.dark(now)) {lure.untempt();lure.nudged.clear();return;}
            if(lure.sated(now)) return;
            Vec3 bulb=bulb();
            if(lure.tempted!=null&&(!alive(lure.tempted)||!AnglerfishRules.tempted(positionOf(lure.tempted).distanceTo(bulb)))) lure.untempt();
            if(now>lure.nudgeUntil) {lure.nudged.clear();return;}
            for(var e:lure.nudged) {
                if(!alive(e)) continue;
                Vec3 at=positionOf(e);
                if(AnglerfishRules.tempted(at.distanceTo(bulb))) {if(lure.tempted==null||lure.tempted==e) lure.tempt(e);continue;}
                push(e,AnglerfishRules.nudge(at,bulb));
            }
        }
    }

    // ---------------------------------------------------------------- 3 the gulp

    /** The gulp: {@link SnapPreyGoal}'s lunge and take, but only after the tell. Satiety is the fish's own clock; a miss rests only
     *  {@link AnglerfishRules#MISS_MIN} to {@link AnglerfishRules#MISS_MAX}. */
    public static class AmbushSnap extends SnapPreyGoal {
        private final Lure lure;

        public AmbushSnap(PathfinderMob mob,Lure lure) {
            super(mob,WildPrey::ok,AnglerfishRules.REACH,AnglerfishRules.MISS_MIN,AnglerfishRules.MISS_MAX,false);
            this.lure=lure;
        }

        /** The only candidate is the tempted prey, and only once the tell has run its course and the fish is hungry. */
        @Override protected List<LivingEntity> candidates(AABB box) {
            var prey=lure.tempted;
            if(prey==null||!lure.tell.winding()||!AnglerfishRules.tellDone(lure.tell.ticks())||lure.sated(now())||!alive(prey)||!box.intersects(boxOf(prey))) return List.of();
            return List.of(prey);
        }
        @Override public void start() {super.start();lure.lunging=true;}
        @Override public void stop() {super.stop();lure.lunging=false;}
        /** The take goes through the tell (BF-G1: EVERY attack passes {@link Tell#strike()}), then the food web, then the satiety. */
        @Override protected void eat(LivingEntity target) {
            if(!accepts(target)||!lure.tell.strike()) return;
            super.eat(target);
            lure.ate(now(),AnglerfishRules.satedFor(random()));
            afterGulp(target);
        }
        /** A herring shoal shies after a gulp (a ball only: a free school has no shoal to tell). */
        protected void afterGulp(LivingEntity target) {
            if(target instanceof ShoalMember member&&member.realisticWorldgen$shoal()!=null) member.realisticWorldgen$shoal().hunted(mob);
        }
    }

    // ---------------------------------------------------------------- 4 the drift

    /** Holds the post, and moves to a new one when a spell without prey has passed or the fish is sated. A fish let out of a bucket
     *  stays within {@link AnglerfishRules#BUCKET_LEASH} of where it was let go. */
    static final class DriftGoal extends Goal {
        private final Anglerfish fish;
        private long idle;
        private BlockPos origin;
        DriftGoal(Anglerfish fish) {this.fish=fish;setFlags(EnumSet.of(Flag.MOVE));}

        @Override public boolean canUse() {return !fish.level().isClientSide()&&fish.isInWater();}
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            var lure=fish.lure();
            if(origin==null) origin=fish.blockPosition();
            if(lure.post==null) lure.post=fish.position();
            idle=AnglerfishRules.idleFor(fish.getRandom());
            if(lure.lastPrey==0) lure.lastPrey=fish.level().getGameTime();
        }
        @Override public void tick() {
            var lure=fish.lure();
            long now=fish.level().getGameTime();
            if(lure.dark(now)&&lure.backTo!=null) {
                moveTo(lure.backTo,now,AnglerfishRules.DRIFT_SPEED);
                fish.drifting=false;
                return;
            }
            lure.backTo=null;
            if(!fish.drifting&&lure.postDue(now,idle)&&now%AnglerfishRules.SCAN_EVERY==fish.getId()%AnglerfishRules.SCAN_EVERY) newPost(now);
            if(fish.drifting&&lure.post.distanceTo(fish.position())<.5) fish.drifting=false;
            moveTo(lure.post,now,AnglerfishRules.DRIFT_SPEED);
        }
        private void moveTo(Vec3 point,long now,double cap) {
            var at=Hover.bobbed(point,now,fish.individual()*6.28);
            fish.setDeltaMovement(Hover.steer(fish.position(),fish.getDeltaMovement(),at,Hover.GAIN,cap));
            if(fish.drifting) fish.getLookControl().setLookAt(point.x,point.y,point.z);
        }
        /** A new post 4 to 10 blocks off inside the band, a free cell of the area (kind POST, capacity 1): twelve anglers never
         *  choose one cell. */
        private void newPost(long now) {
            var lure=fish.lure();
            idle=AnglerfishRules.idleFor(fish.getRandom());
            lure.postTaken(now);
            boolean bucket=fish.fromBucket();
            double radius=bucket?AnglerfishRules.BUCKET_LEASH:AnglerfishRules.POST_MAX;
            var level=fish.level();
            var claims=Spots.Claims.of(level);
            BlockPos got=choosePost(claims,fish.getUUID(),fish.blockPosition(),bucket?origin:fish.blockPosition(),bucket,radius,
                    fish.getRandom(),this::usable,now);
            if(got==null) return;
            lure.post=Vec3.atCenterOf(got);
            fish.drifting=true;
        }
        /** THE POST CHOICE, pure over its arguments: a free cell (kind POST, capacity 1) of the area of {@code kept} within
         *  {@code radius}, at least {@link AnglerfishRules#POST_MIN} from {@code from} (a bucket fish has no minimum); a cell
         *  that is too near is let go again. Null when there is none. */
        public static BlockPos choosePost(Spots.Claims claims,java.util.UUID who,BlockPos from,BlockPos kept,boolean bucket,double radius,
                                          RandomSource random,Predicate<BlockPos> usable,long now) {
            // A cell too near the fish is refused up front (never claimed and let go), so a few tries find a post.
            Predicate<BlockPos> far=c->usable.test(c)&&(bucket||Vec3.atCenterOf(c).distanceTo(Vec3.atCenterOf(from))>=AnglerfishRules.POST_MIN);
            for(int attempt=0;attempt<6;attempt++) {
                var cell=LooseSpots.inArea(claims,LooseSpots.POST,LooseSpots.POST_CAPACITY,who,kept,radius,random,far,now);
                if(cell!=null) return cell;
            }
            return null;
        }
        private boolean usable(BlockPos c) {
            var level=fish.level();
            if(!level.getFluidState(c).is(net.minecraft.tags.FluidTags.WATER)) return false;
            if(fish.fromBucket()) return level.getFluidState(c.above()).is(net.minecraft.tags.FluidTags.WATER);
            return AnglerfishContent.inDarkWater(level,c);
        }
        @Override public void stop() {
            Spots.Claims.of(fish.level()).releaseAll(fish.getUUID());
            fish.drifting=false;
        }
    }
}
