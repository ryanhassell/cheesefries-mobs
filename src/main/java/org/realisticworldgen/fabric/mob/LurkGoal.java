package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** MORE FAUNA G0 (MF-G0g, design/more-fauna/G0.md 0 and RUN4 G7). LYING IN WAIT IN A PLACE, FOR A LONG TIME, AND THEN IN ANOTHER.
 *
 *  The pike lies in its reeds with its snout down the open side of the stand; the sturgeon holds in the deepest cell of its
 *  pool through the day. They are one goal: pick a cell the animal's own predicate calls cover (or deep, or sheltered) within
 *  {@code r} and {@code dy}, swim there, turn to face the most open of its four sides, hold for a stretch drawn between two
 *  bounds, and pick again. The claim kind and its capacity come from the {@link Spec} (a goal never names a kind of its own, so
 *  the pike's {@code LURK} at 1 and the sturgeon's {@code HOLD} at 2 are two callers, and the cards that add the kinds do not
 *  have to compile against this one). The cell is claimed through {@link LooseSpots#nearby} like every other loose spot, so a
 *  dozen animals in one reed bed do not all lie in one cell.
 *
 *  <p>{@link Lurk} is the pure core: it works over a {@link Spots.Env}, a {@link Spots.Mover}, a claims table and a random
 *  source, and is what the tests drive. The goal is a shell that gives it the live level and the mob. The animal reads
 *  {@link #holding()} to answer {@code Concealed.concealed()} (MF-G0b) and to draw the settled fish. */
public class LurkGoal extends Goal {

    /** What a caller says about one way of lurking.
     *  @param kind     the claim kind of the cell it holds (the caller's own byte)
     *  @param capacity how many animals may hold one cell of that kind
     *  @param r        the horizontal reach of the search, in blocks
     *  @param dy       the vertical reach of the search
     *  @param holdMin  the shortest hold, in ticks
     *  @param holdMax  the longest hold, in ticks
     *  @param look     how far each of the four sides is read for openness
     *  @param repick   the shortest wait, in ticks, between two searches that found nothing
     *  @param speed    the speed it swims to the cell at */
    public record Spec(byte kind,int capacity,int r,int dy,int holdMin,int holdMax,int look,int repick,double speed) {
        public Spec {
            if(capacity<1) throw new IllegalArgumentException("capacity "+capacity);
            if(holdMin<1||holdMax<holdMin) throw new IllegalArgumentException("hold "+holdMin+".."+holdMax);
            if(r<1||dy<0||look<1||repick<1) throw new IllegalArgumentException("reach");
        }
    }

    /** How often a held claim is refreshed (well inside {@link Spots#CLAIM_TTL}). */
    public static final int REFRESH_EVERY=20;

    // ---------------------------------------------------------------- the pure core

    /** The side of {@code cell} with the longest run of open cells ({@code look} at most), the first of equals in an order that
     *  starts at a random side (so two animals in one cell do not both pick north). {@code open} is "a mob-sized water cell". */
    public static Direction mostOpen(Predicate<BlockPos> open,BlockPos cell,int look,RandomSource random) {
        var sides=Direction.Plane.HORIZONTAL.stream().toList();
        int start=random.nextInt(sides.size());
        Direction best=sides.get(start);int bestRun=-1;
        for(int k=0;k<sides.size();k++) {
            var side=sides.get((start+k)%sides.size());
            int run=0;
            for(int i=1;i<=look&&open.test(cell.relative(side,i));i++) run++;
            if(run>bestRun) {bestRun=run;best=side;}
        }
        return best;
    }

    /** One lurk: pick, swim, hold, done. {@link Phase#DONE} means "pick again". */
    public static final class Lurk {
        public enum Phase {IDLE,GO,HOLD,DONE}
        private final Spec spec;
        private final Spots.Env env;
        private final Spots.Claims claims;
        private final UUID who;
        private final Spots.Mover mover;
        private final RandomSource random;
        private final Predicate<BlockPos> cover,open;
        private Phase phase=Phase.IDLE;
        private BlockPos cell;
        private Vec3 point;
        private Direction facing=Direction.NORTH;
        private Spots.Approach walk;
        private int hold;
        private long refreshed;

        public Lurk(Spec spec,Spots.Env env,Spots.Claims claims,UUID who,Spots.Mover mover,RandomSource random,
                    Predicate<BlockPos> cover,Predicate<BlockPos> open) {
            this.spec=spec;this.env=env;this.claims=claims;this.who=who;this.mover=mover;this.random=random;this.cover=cover;this.open=open;
        }

        public Phase phase() {return phase;}
        public BlockPos cell() {return cell;}
        public Vec3 point() {return point;}
        public Direction facing() {return facing;}
        public int holdLeft() {return hold;}
        public boolean holding() {return phase==Phase.HOLD;}

        /** Chooses and claims a cell for {@code who}; false when none is free in reach. */
        public boolean pick(BlockPos from,long now) {
            release();
            var got=LooseSpots.nearby(env,claims,spec.kind(),spec.capacity(),who,from,spec.r(),spec.dy(),random,cover,now);
            if(got==null) {phase=Phase.IDLE;return false;}
            cell=got;
            point=LooseSpots.point(got,got.getY()+.5,random,LooseSpots.POINT_R);
            facing=mostOpen(open,got,spec.look(),random);
            hold=spec.holdMin()+random.nextInt(spec.holdMax()-spec.holdMin()+1);
            walk=Spots.approach(mover,point,spec.speed());
            refreshed=now;
            phase=Phase.GO;
            return true;
        }

        /** One goal tick. */
        public Phase tick(long now) {
            return tick(now,p->true);
        }
        public Phase tick(long now,Predicate<BlockPos> keep) {
            if(cell!=null&&!keep.test(cell)) {
                mover.stopPath();
                finish();
                return phase;
            }
            switch(phase) {
                case GO -> {
                    var state=walk.tick();
                    if(state==Spots.State.ARRIVED) phase=Phase.HOLD;
                    else if(state==Spots.State.GAVE_UP) finish();
                }
                case HOLD -> {
                    if(--hold<=0) {finish();break;}
                    if(now-refreshed>=REFRESH_EVERY) {
                        // The claim lapsed or was lost (a long pause): take it again or give the cell up.
                        if(claims.claim(cell,spec.kind(),who,spec.capacity(),now)) refreshed=now;
                        else finish();
                    }
                }
                default -> {}
            }
            return phase;
        }

        private void finish() {
            release();
            phase=Phase.DONE;
        }

        /** Gives the cell back (the goal stopped, or the hold is over). */
        public void release() {
            if(cell!=null) claims.release(cell,spec.kind(),who);
            cell=null;
            walk=null;
            if(phase==Phase.HOLD||phase==Phase.GO) phase=Phase.IDLE;
        }
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Spec spec;
    private final BiPredicate<LevelReader,BlockPos> cover;
    private final BooleanSupplier when;
    private Lurk lurk;
    private final Predicate<BlockPos> keep=this::keepSite;
    private int wait;

    /** @param cover the animal's own cover predicate over a water cell (a bulrush in it or beside it, the depth of the pool)
     *  @param when  whether the animal lurks now (by day for the sturgeon, not in the hunt, not sated); checked every tick */
    public LurkGoal(PathfinderMob mob,Spec spec,BiPredicate<LevelReader,BlockPos> cover,BooleanSupplier when) {
        this.mob=mob;this.spec=spec;this.cover=cover;this.when=when;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(!when.getAsBoolean()||!mob.isInWater()) return false;
        if(--wait>0) return false;
        wait=spec.repick();
        var level=mob.level();
        var env=new Spots.LevelEnv(level);
        lurk=new Lurk(spec,env,Spots.Claims.of(level),mob.getUUID(),Spots.Mover.of(mob),mob.getRandom(),
                c->cover.test(level,c),c->level.hasChunkAt(c)&&level.getFluidState(c).is(net.minecraft.tags.FluidTags.WATER)
                        &&level.getBlockState(c).getCollisionShape(level,c).isEmpty());
        return lurk.pick(mob.blockPosition(),level.getGameTime());
    }
    /** A species may release a post early when its habitat changes. */
    protected boolean keepSite(BlockPos cell) {return true;}

    @Override public boolean canContinueToUse() {
        return lurk!=null&&(lurk.phase()==Lurk.Phase.GO||lurk.phase()==Lurk.Phase.HOLD)&&when.getAsBoolean();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoing(MobBehaviour.Doing.IDLE);
    }
    @Override public void tick() {
        var phase=lurk.tick(mob.level().getGameTime(),keep);
        if(phase!=Lurk.Phase.HOLD) return;
        // Settled: stopped in the water, turned to the open side.
        mob.getNavigation().stop();
        var v=mob.getDeltaMovement();
        mob.setDeltaMovement(v.x*.75,v.y*.75,v.z*.75);
        float yaw=facing().toYRot();
        mob.setYRot(yaw);mob.yBodyRot=yaw;mob.yHeadRot=yaw;
    }
    @Override public void stop() {
        if(lurk!=null) lurk.release();
        mob.getNavigation().stop();
    }

    /** Whether it is lying in its cell right now: what {@code Concealed.concealed()} reads, and what the model draws still. */
    public boolean holding() {return lurk!=null&&lurk.holding();}
    /** The side it faces while it holds (north before the first hold). */
    public Direction facing() {return lurk==null?Direction.NORTH:lurk.facing();}
}
