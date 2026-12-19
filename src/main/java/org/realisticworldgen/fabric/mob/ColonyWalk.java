package org.realisticworldgen.fabric.mob;

import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** Move towards a colony between unsuccessful feeding searches. A new
 * feeding plan, a drink or a threat always takes priority. */
final class ColonyWalk extends Goal {
    private static final int LEG_LIMIT=80,RETRY_AFTER=12;
    private final PathfinderMob animal;
    private final BooleanSupplier hungry;
    private final double speed;
    private DryApproach next, destination;
    private long expires, retry;
    private int legTicks, elapsed, failures;
    private double previous;

    ColonyWalk(PathfinderMob animal,BooleanSupplier hungry,double speed) {
        this.animal=animal;
        this.hungry=hungry;
        this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    void offer(DryApproach colony) {
        next=colony;
        expires=animal.level().getGameTime()+OpenMoundGoal.LOOK_EVERY;
    }

    @Override public boolean canUse() {
        long now=animal.level().getGameTime();
        return next!=null&&now<expires&&now>=retry&&hungry.getAsBoolean();
    }

    @Override public void start() {
        destination=next;
        next=null;
        elapsed=legTicks=failures=0;
        previous=distance();
        animal.getNavigation().stop();
    }

    private double distance() {
        return Math.hypot(destination.x()-animal.getX(),destination.z()-animal.getZ());
    }

    @Override public boolean canContinueToUse() {
        return destination!=null&&elapsed<OpenMoundGoal.WALK_GIVE_UP&&distance()>MoundFinder.LEG&&hungry.getAsBoolean();
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        if(destination==null)return;
        elapsed++;
        if(legTicks>0) {
            legTicks--;
            if(legTicks>0&&(!animal.getNavigation().isDone()||legTicks>LEG_LIMIT-RETRY_AFTER))return;
            double d=distance();
            failures=d<previous-1?0:failures+1;
            previous=d;
            if(failures>=3) {defer();return;}
        }
        double[] step=MoundFinder.leg(animal.getX(),animal.getZ(),destination.x(),destination.z(),animal.getRandom());
        var pos=BlockPos.containing(step[0],animal.getY(),step[1]);
        var level=animal.level();
        if(!level.hasChunkAt(pos)) {defer();return;}
        int y=Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos.getX(),pos.getZ());
        Spots.Mover.of(animal).pathTo(Math.abs(y-animal.getY())<=6?pos.atY(y):pos,speed);
        legTicks=LEG_LIMIT;
    }

    private void defer() {
        retry=animal.level().getGameTime()+2*OpenMoundGoal.LOOK_EVERY;
        destination=null;
    }

    @Override public void stop() {
        destination=next=null;
        animal.getNavigation().stop();
    }
}
