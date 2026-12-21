package org.realisticworldgen.fabric.fauna;

import java.util.function.BooleanSupplier;
import net.minecraft.world.entity.ai.goal.Goal;

/** MF-B17. The faster spring breach is part of one spawning hold. A separate
 * higher-priority MOVE goal would stop (and abort) the migration on every leap. */
final class SturgeonSpring extends Goal {
    private final SturgeonRules.Run run;
    private final Goal journey,breach;
    private final BooleanSupplier poll;
    private final Runnable pause;
    private boolean jumping;

    SturgeonSpring(SturgeonRules.Run run,Goal journey,Goal breach,BooleanSupplier poll,Runnable pause) {
        this.run=run;
        this.journey=journey;
        this.breach=breach;
        this.poll=poll;
        this.pause=pause;
        setFlags(journey.getFlags());
    }

    @Override public boolean canUse() {return journey.canUse();}
    @Override public boolean canContinueToUse() {
        // Only an active breach may keep the journey alive above water.
        return (jumping&&breach.canContinueToUse())||journey.canContinueToUse();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {journey.start();}
    @Override public void stop() {
        if(jumping)breach.stop();
        jumping=false;
        journey.stop();
    }
    @Override public void tick() {
        if(jumping) {
            if(breach.canContinueToUse()) {
                breach.tick();
                return;
            }
            breach.stop();
            jumping=false;
            if(!journey.canContinueToUse())return;
        }
        if(run.stage()==SturgeonRules.Stage.HOLD&&!run.rolling()&&poll.getAsBoolean()&&breach.canUse()) {
            pause.run();
            jumping=true;
            breach.start();
            breach.tick();
            return;
        }
        journey.tick();
    }
}
