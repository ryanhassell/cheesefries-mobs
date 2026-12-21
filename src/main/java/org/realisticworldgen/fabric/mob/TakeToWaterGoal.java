package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** GOING BACK TO SEA. The half of a haul-out every seal, walrus and otter goal in this mod was missing: measured on a
 *  server (BehaviourSmoke, -Psmoke=walrus_time), every walrus put down ashore stayed ashore for the whole of every
 *  watch -- 100% hauled out, four blocks walked -- because the haul-out goal only ever runs FROM the water and nothing
 *  sent an animal back into it. This does, when the animal says it wants to go (a walrus: when it is hungry), and it
 *  goes to water DEEP enough to swim in, since a haul-out's own waterline is a puddle beside a beach.
 *
 *  <h2>Cheap</h2>
 *  Check nearby entries on every search and rotate the more distant samples between searches. */
public final class TakeToWaterGoal extends Goal {
    public static final int LOOK_EVERY=40,RANGE=24,FAR=56,DEEP=2,WALK_LIMIT=700;

    private final PathfinderMob mob;
    private final double speed;
    private final BooleanSupplier wants;
    private BlockPos water;
    private int look,walking,phase;

    public TakeToWaterGoal(PathfinderMob mob,double speed,BooleanSupplier wants) {
        this.mob=mob;this.speed=speed;this.wants=wants;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.JUMP));
    }
    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()||mob.isPassenger()||mob.isInWater()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(!wants.getAsBoolean()) return false;
        water=find(mob.level(),mob.blockPosition(),phase);
        phase=(phase+1)&7;
        return water!=null;
    }
    @Override public boolean canContinueToUse() {
        return water!=null&&walking<WALK_LIMIT&&mob.isAlive()&&!mob.isPassenger()&&!mob.isInWater()
                &&water.distChessboard(mob.blockPosition())<=FAR&&wants.getAsBoolean()
                &&mob.level().hasChunkAt(water)&&swimmable(mob.level(),water);
    }
    @Override public void start() {
        walking=0;
        if(!canContinueToUse()) {water=null;return;}
        mob.getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,speed);
    }
    @Override public void stop() {
        if(water!=null&&!mob.isPassenger()) {
            mob.getNavigation().stop();
            mob.getMoveControl().setWait();
        }
        water=null;
    }
    @Override public void tick() {
        // The shore can freeze or drain between the selector check and the final push.
        if(!canContinueToUse()) {stop();return;}
        walking++;
        if(mob.getNavigation().isDone()) {
            // The last step in is a slide off the edge, which navigation will not always take by itself.
            double dx=water.getX()+.5-mob.getX(),dz=water.getZ()+.5-mob.getZ(),d=Math.max(.1,Math.hypot(dx,dz));
            mob.getMoveControl().setWantedPosition(water.getX()+.5,water.getY(),water.getZ()+.5,speed);
            if(d<4) mob.setDeltaMovement(mob.getDeltaMovement().add(dx/d*.04,0,dz/d*.04));
        }
    }

    private static boolean swimmable(LevelReader level,BlockPos surface) {
        var above=surface.above();
        var head=level.getBlockState(above);
        if(!head.getFluidState().isEmpty()||!head.getCollisionShape(level,above).isEmpty()) return false;
        for(int d=0;d<DEEP;d++) {
            var cell=surface.below(d);
            var state=level.getBlockState(cell);
            if(!state.getFluidState().is(FluidTags.WATER)||!state.getCollisionShape(level,cell).isEmpty()) return false;
        }
        return true;
    }
    // Never skip a possible slide into the water. Further out, a stationary animal covers
    // both halves of the checkerboard in two searches and all eight distant samples in eight.
    private static boolean sample(int r,int dx,int dz,int phase) {
        if(r<=4) return true;
        if(r<=RANGE) return ((dx+dz)&1)==(phase&1);
        return ((dx+dz)&3)==(phase&3)&&(dx&1)==(phase>>2);
    }

    static BlockPos find(LevelReader level,BlockPos from,int phase) {
        var cursor=new BlockPos.MutableBlockPos();
        // Traverse just the perimeter of each square, counting the RANGE boundary only once.
        for(int r=1;r<=FAR;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz+=(Math.abs(dx)==r?1:2*r)) {
            if(!sample(r,dx,dz,phase)) continue;
            if(!level.hasChunkAt(cursor.set(from.getX()+dx,from.getY(),from.getZ()+dz))) continue;
            // Down as far as a bluff: a haul-out can stand five or six blocks over the sea.
            for(int dy=1;dy>=-9;dy--) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                if(!level.getFluidState(cursor).is(FluidTags.WATER)) continue;
                if(swimmable(level,cursor)) return cursor.immutable();
                break;
            }
        }
        return null;
    }
}
