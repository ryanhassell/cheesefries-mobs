package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** SMALL FAUNA 2.23 (SF2-29). The octopus's night hunt: scans for a crab or hermit crab within {@link Octopus#HUNT_RANGE} on the
 *  bed in water at most once every {@link Octopus#HUNT_SCAN} ticks (a small box, never a radius search), claims it so no other
 *  octopus stalks it, and drives the approach and the pounce in the octopus. It never takes a crab with a custom name or
 *  persistence required (the food web refuses those before the claim). A meal satiates the octopus for
 *  {@link Octopus#SATIATED_TICKS}, and the goal does not start while it is. */
public final class DenHuntGoal extends Goal {
    private final Octopus octopus;
    private LivingEntity found;
    private int nextScan;

    public DenHuntGoal(Octopus octopus) {
        this.octopus=octopus;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    @Override public boolean canUse() {
        if(!octopus.canHunt()) return false;
        if(octopus.tickCount<nextScan) return false;
        nextScan=octopus.tickCount+Octopus.HUNT_SCAN;
        found=octopus.findPrey();
        return found!=null;
    }
    @Override public boolean canContinueToUse() {return octopus.hunting&&octopus.preyValid();}
    @Override public void start() {octopus.beginHunt(found);}
    @Override public void tick() {octopus.huntStep();}
    @Override public void stop() {
        octopus.endHunt();
        found=null;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
}
