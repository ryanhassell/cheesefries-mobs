package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;

import java.util.EnumSet;
import java.util.function.Predicate;

/** R331, R366. GOING UP, AND STAYING UP: an animal whose answer to everything is a ledge.
 *
 *  R331: "an animal that stands where a player cannot follow, on ledges a block wide". That is a behaviour and not a
 *  statistic, and it is the one this goal is. A cliff animal given nothing but a stroll goal walks along the bottom
 *  of the cliff, because a wandering mob picks a reachable point at random and most reachable points are down. So it
 *  has to WANT height, all the time, and want it more when something is coming -- which is the whole difference
 *  between an animal that lives on a crag and an animal that happens to have spawned on one.
 *
 *  <h2>How it finds up</h2>
 *  Not by scanning a volume. It samples a ring of columns out to {@link #LOOK} and takes the highest standable block
 *  in each, which is a few dozen block reads on a clock, then walks to the best one -- and "best" is HIGHER THAN
 *  HERE by enough to be worth the walk, so an animal already on a summit does not shuffle between two blocks of the
 *  same height for ever. A narrow ledge is not treated specially and does not need to be: vanilla's own walk
 *  evaluator will path a mob narrower than a block onto a block-wide shelf, and the animal being narrow is what
 *  makes R331's ledge work.
 *
 *  <h2>Frightened is higher</h2>
 *  When something the caller fears is near, the goal runs immediately rather than on its clock, it accepts a smaller
 *  gain, and it pays for it with speed -- so a player walking up a scree slope watches the animal climb away from
 *  them rather than run along the contour, which is the thing R331 promises and the thing a flee goal would get
 *  wrong.
 *
 *  <h2>Cheap</h2>
 *  The ring sample runs at most once every {@link #LOOK_EVERY} ticks at rest, and the frightened path is a single
 *  entity query on {@link MobBehaviour#SEARCH_EVERY}. While the animal is walking, the goal does nothing at all. */
public class HighGroundGoal extends Goal {
    /** How far out it looks for higher ground, how many directions it samples, and how far up and down a column is
     *  searched for a place to stand. */
    public static final int LOOK=20,SPOKES=12,UP=16,DOWN=10;
    /** How often it goes looking when nothing is wrong, and how much higher a spot has to be to be worth walking to.
     *  Three blocks, because a one-block gain is a shuffle and a player watching a shuffling animal sees a bug. */
    public static final int LOOK_EVERY=120,WORTH_IT=3,WORTH_IT_SCARED=1;
    /** How long it stands on the high ground before it thinks about anything else. */
    public static final int HOLD=200;

    private final PathfinderMob mob;
    private final double speed,scaredSpeed;
    private final Predicate<net.minecraft.world.entity.Entity> feared;
    private final double afraidWithin;

    private BlockPos going;
    /** BIRDS-NESTS 2.7 (BN-6): the walk to a jittered point on the summit, not to its block centre. */
    private Spots.Approach approach;
    private int look,search,holding;
    private boolean scared;

    public HighGroundGoal(PathfinderMob mob,double speed,double scaredSpeed,double afraidWithin,
            Predicate<net.minecraft.world.entity.Entity> feared) {
        this.mob=mob;this.speed=speed;this.scaredSpeed=scaredSpeed;
        this.afraidWithin=afraidWithin;this.feared=feared;
        setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||mob.isInWater()) return false;
        // The cheap gate first: is anything coming? Only then the expensive one, which is the ring of columns.
        scared=false;
        if(--search<=0) {
            search=MobBehaviour.SEARCH_EVERY;
            scared=MobBehaviour.feared(mob,afraidWithin,feared)!=null;
        }
        if(!scared) {
            if(holding>0) {holding--;return false;}
            if(--look>0) return false;
            look=LOOK_EVERY;
        }
        going=higher(mob,scared?WORTH_IT_SCARED:WORTH_IT);
        return going!=null;
    }
    @Override public boolean canContinueToUse() {
        return going!=null&&approach!=null&&approach.state()==Spots.State.MOVING;
    }
    @Override public void start() {
        var point=Spots.jitter(new Spots.LevelEnv(mob.level()),going,mob.getRandom(),LooseSpots.POINT_R);
        approach=Spots.approach(mob,point,scared?scaredSpeed:speed);
    }
    @Override public void tick() {
        if(approach==null) return;
        if(mob.tickCount%20==0) Spots.Claims.of(mob.level()).refresh(going,LooseSpots.SUMMIT,mob.getUUID(),mob.level().getGameTime());
        approach.tick();
    }
    @Override public void stop() {
        if(going!=null) Spots.Claims.of(mob.level()).release(going,LooseSpots.SUMMIT,mob.getUUID());
        going=null;approach=null;holding=HOLD;
        mob.getNavigation().stop();
    }

    /** A standable block within reach that is at least {@code gain} blocks above where the animal is, chosen LOOSELY
     *  ({@link LooseSpots#summit}): of the summit columns on twelve spokes at four distances (random phase and radius per call)
     *  one by softmax over the height, a top that fewer than two animals hold. Was the single highest column of a fixed ring, so
     *  every animal of a crag asked in the same tick went to the same block. */
    public static BlockPos higher(PathfinderMob mob,int gain) {
        var level=mob.level();
        return LooseSpots.summit(mob.blockPosition(),LOOK,SPOKES,UP,DOWN,gain,mob.getRandom(),loadedSummits(level,c->standable(level,c)),
                Spots.Claims.of(level),mob.getUUID(),level.getGameTime());
    }
    // This search runs before a bighorn can start its salt visit. The summit
    // sampler walks each column top-down, so check readiness once per column.
    static Predicate<BlockPos> loadedSummits(net.minecraft.world.level.LevelReader level,Predicate<BlockPos> test) {
        return new Predicate<>() {
            private long previous=Long.MIN_VALUE;
            private boolean ready;
            @Override public boolean test(BlockPos at) {
                long column=BlockPos.asLong(at.getX(),0,at.getZ());
                if(column!=previous) {
                    previous=column;
                    ready=MineralLicks.ready(level,at);
                }
                return ready&&test.test(at);
            }
        };
    }
    /** Room to stand, solid under it, dry. Deliberately asks for ONE block of clearance beside nothing at all: a
     *  ledge a block wide is exactly what R331's animal lives on, and any test for elbow room refuses every one of
     *  them. */
    public static boolean standable(Level level,BlockPos at) {
        if(!level.getBlockState(at).isAir()||!level.getBlockState(at.above()).isAir()) return false;
        var under=level.getBlockState(at.below());
        return under.isSolid()&&!under.getFluidState().is(FluidTags.WATER);
    }
    /** Whether the animal is climbing away from something rather than just going up, which the model draws as a
     *  head-up, quick-footed climb instead of a browse-and-amble. */
    public boolean fleeingUpward() {return going!=null&&scared;}
}
