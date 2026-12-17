package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R292, R366. DOING NOTHING, FOR A LONG TIME, ON PURPOSE.
 *
 *  Most animals in this mod are busy. A few are the opposite, and their stillness is the whole of what they are: a cave
 *  olm lies on the floor of a pool for hours because there is nothing in a cave worth spending energy on, a moray sits
 *  in its hole, a crocodile lies in the shallows. R334 asks for idle MOTION at rest -- breathing, a gill, a blink -- and
 *  that is a matter for the model; what this goal does is stop the animal MOVING, which is a different thing and is
 *  what makes the idle motion readable at all. An animal that random-walks slowly does not read as still; it reads as
 *  an animal with somewhere to be that it is bad at getting to.
 *
 *  It is the cheapest goal in the package and it is meant to be: it is the lowest-priority thing an animal does, it
 *  takes the navigation and holds it stopped, and it costs one decrement a tick and nothing else. No search, no query,
 *  no block read. An animal spending nine tenths of its life in this goal spends nine tenths of its life costing
 *  nothing, which is what lets one be rare AND long-lived without being expensive.
 *
 *  The stretch is drawn per lie, between the two given, so two of them side by side do not stir at the same moment. */
public class LieStillGoal extends Goal {
    private final PathfinderMob mob;
    private final int shortest,longest;
    /** What says the animal has been disturbed. While it answers true the animal will not lie down, and one already
     *  lying gets up: the DISTURBANCE is the animal's own business -- a player too close, a blow, prey going past --
     *  and this goal only needs to be told. */
    private final BooleanSupplier disturbed;
    /** How much of its speed it keeps each tick while settling: a still animal drifts to a stop rather than stopping
     *  dead, which is what a body in water does. */
    private static final double SETTLE=.75;
    private int lie;

    public LieStillGoal(PathfinderMob mob,int shortest,int longest,BooleanSupplier disturbed) {
        this.mob=mob;this.shortest=shortest;this.longest=longest;this.disturbed=disturbed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP));
    }

    @Override public boolean canUse() {return !disturbed.getAsBoolean();}
    @Override public boolean canContinueToUse() {return lie>0&&!disturbed.getAsBoolean();}
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void start() {
        lie=shortest+mob.getRandom().nextInt(Math.max(1,longest-shortest+1));
        mob.getNavigation().stop();
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoing(MobBehaviour.Doing.SLEEP);
    }
    @Override public void tick() {
        lie--;
        mob.getNavigation().stop();
        mob.setDeltaMovement(mob.getDeltaMovement().multiply(SETTLE,SETTLE,SETTLE));
    }
    @Override public void stop() {
        lie=0;
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoing(MobBehaviour.Doing.IDLE);
    }
    /** Whether the animal is lying still right now, which the model reads to hold it on the bottom. */
    public boolean lying() {return lie>0;}
}
