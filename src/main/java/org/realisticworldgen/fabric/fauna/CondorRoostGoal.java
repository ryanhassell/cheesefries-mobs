package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.ai.goal.Goal;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;

/** BIG FAUNA BF-B9 (1.10). At night a condor is on a ledge: if it is not perched when the dark comes (it fed on a plain, or the bout ended
 *  low) it flies to a claimed ledge within {@link CondorSpots#ROOST_R} ({@link Condor#comeDown}) and the base's perch goal settles it there
 *  with a long night dwell ({@link Condor#NIGHT_DWELL}). The ask is a countdown of {@link #ASK_EVERY} ticks. The ledge claim
 *  ({@link CondorSpots#ROOST}) is held while it flies. */
public final class CondorRoostGoal extends Goal {
    public static final int ASK_EVERY=200;
    private final Condor bird;
    private int ask,keep;

    public CondorRoostGoal(Condor bird) {
        this.bird=bird;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    @Override public boolean canUse() {
        if(bird.level().isClientSide()||bird.isBaby()||bird.soaring()||bird.flight().flying()) return false;
        if(--ask>0) return false;
        ask=ASK_EVERY+bird.getRandom().nextInt(ASK_EVERY);
        return Condor.night(bird.level().getDefaultClockTime())&&!bird.perched()&&bird.onGround();
    }
    @Override public boolean canContinueToUse() {return bird.flight().flying()&&!bird.level().isClientSide();}
    @Override public void start() {bird.comeDown();}
    @Override public boolean requiresUpdateEveryTick() {return false;}
    /** The claim is kept fresh for the length of the flight, so a ledge two birds were sent to is not given to a third. */
    @Override public void tick() {
        if(bird.level().isClientSide()||bird.roost()==null||--keep>0) return;
        keep=20;
        Spots.Claims.of(bird.level()).refresh(bird.roost(),CondorSpots.ROOST,bird.getUUID(),bird.level().getGameTime());
    }
    @Override public void stop() {
        if(bird.roost()!=null) Spots.Claims.of(bird.level()).release(bird.roost(),CondorSpots.ROOST,bird.getUUID());
        bird.perchAgain();
    }
}
