package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R296 and every animal whose home is the water: ASHORE AND NOT MEANING TO BE, IT GOES BACK. A sea otter that has
 *  finished resting on a rock, a seal, a penguin at the end of its stint on the ice, a turtle that came up the wrong beach.
 *
 *  {@link FleeToWaterGoal} runs for the water when something frightens the animal; this is the calm half, for the animal
 *  that is simply in the wrong place -- put down by a spawn egg, washed up, or done with its haul-out. The caller says
 *  when it is content to stay ashore (resting on its rock), and otherwise the animal walks to the nearest water.
 *
 *  Cheap: the water search reads blocks in rings and runs at most once every {@link MobBehaviour#SEARCH_EVERY} ticks
 *  while the animal is ashore, never in the water. */
public class ReturnToWaterGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed;
    private final int reach;
    private final BooleanSupplier content;
    private BlockPos water;
    private int search;

    /** @param reach how far it looks for water, blocks.
     *  @param content whether it is content to stay ashore just now. */
    public ReturnToWaterGoal(PathfinderMob mob,double speed,int reach,BooleanSupplier content) {
        this.mob=mob;this.speed=speed;this.reach=reach;this.content=content;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override public boolean canUse() {
        if(mob.isInWater()||mob.isPassenger()||!mob.onGround()||content.getAsBoolean()) return false;
        if(search>0) {search--;return false;}
        search=MobBehaviour.SEARCH_EVERY;
        water=ShoreEntry.find(mob.level(),mob.blockPosition(),reach,3,1,RandomSource.create());
        return water!=null;
    }
    @Override public boolean canContinueToUse() {
        return water!=null&&!mob.isInWater()&&!mob.getNavigation().isDone()&&!content.getAsBoolean()
                &&ShoreEntry.open(mob.level(),water);
    }
    @Override public void start() {
        if(!ShoreEntry.open(mob.level(),water)) {water=null;return;}
        mob.getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,speed);
    }
    @Override public void stop() {mob.getNavigation().stop();water=null;}
}
