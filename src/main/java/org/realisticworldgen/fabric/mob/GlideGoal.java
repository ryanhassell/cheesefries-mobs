package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R401. THE GLIDE: pick a real tree, launch at it, and land on its trunk on all fours.
 *
 *  The requirement is specific about the order, and the order is the whole difference between an animal that glides and
 *  a mob with a slow-fall effect on it: <em>"It picks a real target tree before it jumps, and it will not launch where
 *  it would land short."</em> So this goal never starts a glide it has not already proved:
 *
 *  <ol>
 *  <li>it must be UP -- {@link #LEAST_HEIGHT} blocks clear of the ground under it, which it got by climbing;</li>
 *  <li>it samples trunks in the ring between {@link #NEAREST} and {@link #FURTHEST} blocks, DOWNHILL of it;</li>
 *  <li>each candidate is put to {@link GliderFlight#wouldReach}, which is arithmetic on the animal's own glide ratio;
 *      the first that passes is the tree, and if none passes there is no glide and the animal climbs down instead;</li>
 *  <li>{@link GliderFlight} then flies it -- launch, line, flare -- and the goal's only remaining job is to notice the
 *      landing and take hold of the new trunk.</li>
 *  </ol>
 *
 *  A glide is also the one thing this animal does that a player can see from a long way off, so it is deliberately not
 *  rare: a glider that has climbed a tree at night and has somewhere to be will take the air rather than walk. What
 *  stops it being constant is that it costs all the height it just spent a climb earning. */
public final class GlideGoal extends Goal {
    /** How far off the ground it has to be before a glide is a glide rather than a hop. */
    public static final int LEAST_HEIGHT=5;
    /** The ring it looks for a tree in, and how many columns it samples. */
    public static final int NEAREST=6,FURTHEST=34,TRIES=14;
    /** How far below itself it will accept a trunk top. */
    public static final int FALL_BELOW=26;
    /** How often it thinks about gliding. */
    public static final int THINK_EVERY=30;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final ClimbTrunkGoal.Climber climber;
    private final GliderFlight flight;
    /** Whether it is willing to be in the air at all: down by day, and OFF while an owl is up (R313). */
    private final BooleanSupplier willing;
    private BlockPos target;
    private int think;

    public GlideGoal(PathfinderMob mob,MobBehaviour.Busy busy,ClimbTrunkGoal.Climber climber,GliderFlight flight,
            BooleanSupplier willing) {
        this.mob=mob;this.busy=busy;this.climber=climber;this.flight=flight;this.willing=willing;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.JUMP,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||flight.gliding()||!willing.getAsBoolean()) return false;
        if(mob.isPassenger()||mob.isInWater()) return false;
        if(--think>0) return false;
        think=THINK_EVERY;
        if(clearBelow()<LEAST_HEIGHT) return false;
        // The sampling and the reach test are the whole of the decision, and they are in this order on purpose: the
        // sample is cheap and the reach test is cheaper, so a glider in a meadow spends nothing finding that out.
        var found=Trees.glideTarget(mob.level(),mob.blockPosition(),mob.getRandom(),NEAREST,FURTHEST,TRIES,FALL_BELOW);
        if(found==null) return false;
        if(!flight.wouldReach(mob.position(),found)) return false;
        target=found;
        return true;
    }
    @Override public boolean canContinueToUse() {return flight.gliding();}
    @Override public void start() {
        climber.climbing(false);
        climber.headDown(false);
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.GLIDE);
        flight.launch(target);
    }
    @Override public void stop() {
        if(flight.gliding()) flight.stop();
        busy.setDoing(MobBehaviour.Doing.IDLE);
        target=null;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        busy.setDoing(MobBehaviour.Doing.GLIDE);
        // The flight itself is ticked by the animal, once, wherever it is in its goal list -- a glide driven from two
        // places would double every velocity it sets. All this does is watch it land.
        if(flight.arrived()||!flight.gliding()) {
            var landed=flight.target()!=null?flight.target():target;
            if(landed!=null) climber.onTrunk(landed);
            busy.setDoing(MobBehaviour.Doing.IDLE);
        } else {
            busy.setDoingPhase(flight.flare());
        }
    }

    /** How far the ground is under it, up to what a glide needs: the cheap version of "is it up a tree". */
    private int clearBelow() {
        var level=mob.level();
        var cursor=mob.blockPosition().mutable();
        for(int i=1;i<=LEAST_HEIGHT+3;i++) {
            cursor.move(0,-1,0);
            if(level.getBlockState(cursor).isSolid()) return i-1;
        }
        return LEAST_HEIGHT+3;
    }
}
