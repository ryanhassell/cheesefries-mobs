package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.Predicate;

/** R366. Runs for water when a body comes near: a crab scuttling for the tide, a turtle for the surf, an otter for the
 *  river. Not a panic goal -- an animal that panics runs anywhere, and these animals run somewhere specific, which is
 *  the difference a player notices.
 *
 *  Cheap by construction. The entity search runs every tick because it is a box query over loaded entities and is what
 *  decides everything; the WATER search, which reads blocks, runs only when something is actually frightening the
 *  animal, and then at most once every {@link MobBehaviour#SEARCH_EVERY} ticks. Standing on a quiet beach the goal
 *  costs one entity query a tick and no block reads at all. */
public class FleeToWaterGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed;
    private final double frightened;
    private final int reach,down,up;
    private final Predicate<Entity> feared;
    private BlockPos water;
    private int search;

    /** @param frightened how close something has to come, in blocks.
     *  @param reach how far the animal will look for water. */
    public FleeToWaterGoal(PathfinderMob mob,double speed,double frightened,int reach,Predicate<Entity> feared) {
        this.mob=mob;this.speed=speed;this.frightened=frightened;this.reach=reach;this.feared=feared;
        down=2;up=1;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public FleeToWaterGoal(PathfinderMob mob,double speed,double frightened,int reach) {
        this(mob,speed,frightened,reach,MobBehaviour.A_BODY_COMING);
    }

    @Override public boolean canUse() {
        if(mob.isInWater()) return false;
        var near=MobBehaviour.feared(mob,frightened,feared);
        if(near==null) {water=null;return false;}
        if(search>0) {search--;return foundWater();}
        search=MobBehaviour.SEARCH_EVERY;
        // Water on the far side of the thing frightening it is no escape, so the search is centred a little AWAY from
        // it: the same tide, reached by going the right way round.
        double dx=mob.getX()-near.getX(),dz=mob.getZ()-near.getZ();
        double length=Math.sqrt(dx*dx+dz*dz);
        var from=length<.01?mob.blockPosition()
                :BlockPos.containing(mob.getX()+dx/length*2,mob.getY(),mob.getZ()+dz/length*2);
        water=ShoreEntry.find(mob.level(),from,reach,down,up,RandomSource.create());
        if(water==null) water=ShoreEntry.find(mob.level(),mob.blockPosition(),reach,down,up,RandomSource.create());
        return water!=null;
    }
    @Override public boolean canContinueToUse() {
        return water!=null&&!mob.isInWater()&&!mob.getNavigation().isDone()&&foundWater();
    }
    @Override public void start() {
        if(!foundWater()) {water=null;return;}
        if(mob instanceof MobBehaviour.Alarmable alarmable) alarmable.setAlarm(true);
        mob.getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,speed);
    }
    @Override public void stop() {
        if(mob instanceof MobBehaviour.Alarmable alarmable) alarmable.setAlarm(false);
        mob.getNavigation().stop();
        water=null;
    }
    /** Whether the animal could find water at all -- which is what {@link HoldGroundGoal} needs to know to decide that
     *  it is cornered, and the reason the two goals are written against each other rather than separately. */
    public boolean foundWater() {return ShoreEntry.open(mob.level(),water);}
}
