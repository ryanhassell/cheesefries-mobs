package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** R363. WARY OF WHAT HUNTS IT, AND SAFE IN THE OTHER ELEMENT. An animal that lives on the line between land and sea
 *  is hunted from both sides, and its answer is always the same: be where the hunter is not. A walrus hauled out with a
 *  polar bear coming down the beach goes into the water, where a bear is no match for it; a walrus in the water with an
 *  orca about gets OUT, onto the shore or the ice, where an orca cannot follow. So this goal takes two kinds of threat
 *  -- one ashore, one afloat -- and on sight of either sends the animal to the refuge the other element offers: the
 *  nearest deep water away from a land hunter, the nearest haul-out away from a sea hunter.
 *
 *  <h2>A herd goes together</h2>
 *  The first animal to see the hunter tells every one of its kind within {@link #WARN} blocks ({@link Herd#startle}),
 *  so a beach of walruses stampedes for the water at once rather than one at a time -- which is the stampede a real
 *  haul-out has, and the thing a player sees if a bear comes down on one.
 *
 *  <h2>Cheap</h2>
 *  One box query every {@link #LOOK_EVERY} ticks; the refuge search only when there is something to flee. */
public final class FleeToRefugeGoal extends Goal {
    public static final int LOOK_EVERY=10,SEARCH=40,FLEE_FOR=400;
    public static final double WARN=18;

    /** An animal a herd-mate can startle. */
    public interface Herd {
        void startle(Entity threat);
        Entity startled();
    }

    private final PathfinderMob mob;
    private final Predicate<Entity> landThreat,seaThreat;
    private final double landReach,seaReach,speed;
    private final Consumer<Boolean> fleeing;
    private Entity threat;
    private Vec3 refuge;
    /** BIRDS-NESTS 2.7 (BN-6): the run to the refuge point (a path to its block, then a steer to the exact jittered point). */
    private Spots.Approach run;
    private int look,timer;

    public FleeToRefugeGoal(PathfinderMob mob,Predicate<Entity> landThreat,double landReach,Predicate<Entity> seaThreat,
                            double seaReach,double speed,Consumer<Boolean> fleeing) {
        this.mob=mob;this.landThreat=landThreat;this.landReach=landReach;this.seaThreat=seaThreat;
        this.seaReach=seaReach;this.speed=speed;this.fleeing=fleeing;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.JUMP,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(mob instanceof Herd herd&&herd.startled()!=null&&herd.startled().isAlive()) threat=herd.startled();
        else {
            if(--look>0) return false;
            look=LOOK_EVERY;
            boolean wet=mob.isInWater();
            double reach=wet?seaReach:landReach;
            var fearing=wet?seaThreat:landThreat;
            threat=MobBehaviour.nearest(mob,reach,e->e.isAlive()&&fearing.test(e));
            if(threat==null) return false;
            warn();
        }
        refuge=findRefuge();
        return refuge!=null;
    }
    @Override public boolean canContinueToUse() {
        if(refuge==null||threat==null||timer>=FLEE_FOR) return false;
        // Safe: in the water from a land hunter, out of it from a sea hunter.
        boolean wet=mob.isInWater();
        return landThreat.test(threat)?!wet||mob.position().distanceTo(refuge)>2:wet||mob.position().distanceTo(refuge)>1.5;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        timer=0;fleeing.accept(true);
        run=Spots.approach(mob,refuge,speed);
    }
    @Override public void stop() {
        fleeing.accept(false);threat=null;refuge=null;run=null;
        if(mob instanceof Herd herd) herd.startle(null);
    }
    @Override public void tick() {
        timer++;
        if(run!=null&&run.state()==Spots.State.MOVING) run.tick();
        if(mob.isInWater()) SwimControl.steer(mob,refuge.x,refuge.y,refuge.z,speed);
    }

    /** Every herd-mate within reach is startled by the same hunter. */
    private void warn() {
        for(var other:mob.level().getEntitiesOfClass(LivingEntity.class,mob.getBoundingBox().inflate(WARN),
                e->e!=mob&&e.getType()==mob.getType()&&e instanceof Herd))
            if(((Herd)other).startled()==null) ((Herd)other).startle(threat);
    }

    /** Deep water away from a land hunter, a haul-out away from a sea hunter; the best of what is near by how much
     *  further from the hunter it takes the animal. */
    private Vec3 findRefuge() {
        var level=mob.level();
        boolean toWater=landThreat.test(threat);
        // BIRDS-NESTS 2.7 (BN-6): loose. A grid of random phase, every column's first refuge cell collected, one picked by
        // softmax and claimed (three to a cell), the point jittered inside it. Was the argmax of a fixed grid: the whole herd
        // ran to one block.
        var cell=LooseSpots.refuge(mob.blockPosition(),SEARCH,3,3,9,mob.getRandom(),c->{
            if(toWater) {
                // Any water will do to get into; deep water is better, and is scored so.
                if(!(level.getFluidState(c).is(FluidTags.WATER)&&level.getFluidState(c.above()).isEmpty())) return LooseSpots.NO;
                return level.getFluidState(c.below()).is(FluidTags.WATER)?LooseSpots.DEEP:LooseSpots.OK;
            }
            boolean ok=level.getBlockState(c).isAir()&&level.getFluidState(c).isEmpty()
                    &&level.getBlockState(c.below()).isSolid()&&level.getBlockState(c.above()).isAir();
            if(!ok) return LooseSpots.NO;
            for(var side:Direction.Plane.HORIZONTAL) if(level.getFluidState(c.relative(side)).is(FluidTags.WATER)) return LooseSpots.OK;
            return LooseSpots.NO;
        },threat.position(),mob.position(),Spots.Claims.of(level),mob.getUUID(),level.getGameTime());
        Vec3 best=cell==null?null:LooseSpots.point(cell,cell.getY(),mob.getRandom(),LooseSpots.POINT_R);
        if(best==null&&!toWater) {
            // No shore in reach: swim straight away from the hunter instead, on a slightly different bearing each time.
            var away=mob.position().subtract(threat.position()).normalize().yRot((float)((mob.getRandom().nextDouble()*2-1)*.5)).scale(12);
            best=mob.position().add(away.x,0,away.z);
        }
        return best;
    }
}
