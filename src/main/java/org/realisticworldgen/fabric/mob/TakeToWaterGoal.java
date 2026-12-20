package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** GOING BACK TO SEA. The half of a haul-out every seal, walrus and otter goal in this mod was missing: measured on a
 *  server (BehaviourSmoke, -Psmoke=walrus_time), every walrus put down ashore stayed ashore for the whole of every
 *  watch -- 100% hauled out, four blocks walked -- because the haul-out goal only ever runs FROM the water and nothing
 *  sent an animal back into it. This does, when the animal says it wants to go (a walrus: when it is hungry), and it
 *  goes to water DEEP enough to swim in, since a haul-out's own waterline is a puddle beside a beach.
 *
 *  <h2>Cheap</h2>
 *  A look at most once every {@link #LOOK_EVERY} ticks, as expanding shells out to {@link #RANGE}, stepped by two. */
public final class TakeToWaterGoal extends Goal {
    public static final int LOOK_EVERY=40,RANGE=24,FAR=56,DEEP=2,WALK_LIMIT=700;

    private final PathfinderMob mob;
    private final double speed;
    private final BooleanSupplier wants;
    private BlockPos water;
    private int look,walking;

    public TakeToWaterGoal(PathfinderMob mob,double speed,BooleanSupplier wants) {
        this.mob=mob;this.speed=speed;this.wants=wants;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.JUMP));
    }
    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()||mob.isPassenger()||mob.isInWater()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(!wants.getAsBoolean()) return false;
        water=find();
        return water!=null;
    }
    @Override public boolean canContinueToUse() {
        return water!=null&&walking<WALK_LIMIT&&mob.isAlive()&&!mob.isPassenger()&&!mob.isInWater()
                &&water.distChessboard(mob.blockPosition())<=FAR&&wants.getAsBoolean()
                &&mob.level().hasChunkAt(water)&&swimmable(water);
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

    /** The nearest water at least {@link #DEEP} deep, its surface block: closely out to {@link #RANGE}, and then more
     *  coarsely out to {@link #FAR} -- measured, a walrus put down a few blocks further up a beach than the close
     *  search reached never went back to sea at all, and could not run from a bear either. */
    private BlockPos find() {
        var near=find(1,RANGE,2);
        return near!=null?near:find(RANGE,FAR,4);
    }
    private boolean swimmable(BlockPos surface) {
        var level=mob.level();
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
    private BlockPos find(int from0,int to,int step) {
        var level=mob.level();
        var from=mob.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=from0;r<=to;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r||Math.floorMod(dx+dz,step)!=0||Math.floorMod(dx,step/2)!=0) continue;
            if(!level.hasChunkAt(cursor.set(from.getX()+dx,from.getY(),from.getZ()+dz))) continue;
            // Down as far as a bluff: a haul-out can stand five or six blocks over the sea.
            for(int dy=1;dy>=-9;dy--) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                if(!level.getFluidState(cursor).is(FluidTags.WATER)) continue;
                if(swimmable(cursor)) return cursor.immutable();
                break;
            }
        }
        return null;
    }
}
