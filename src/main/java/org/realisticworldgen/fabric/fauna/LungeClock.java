package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.mob.AmbushGoal;

/** The crocodile's lunge clock as a pure rule (no entity, so a unit test can drive it). */
public final class LungeClock {
    private LungeClock() {}
    /** 0 to 1 through the lunge's ticks. The synced work byte reaches the client before the entity's own tick, so the clock starts one tick ahead: {@code tickCount-lungeFrom-1} puts the
     *  first drawn frame at 0 (the held tell, the jaw shut) and the strike rises from there. Floored at 0, it never falls once risen, and past the lunge's ticks it holds 1 (the recovery's rest),
     *  so a work byte that outlasts the clock holds rest and never flashes the tell. */
    public static float progress(int tickCount,int lungeFrom,float partialTicks) {
        float done=Math.max(0F,tickCount-lungeFrom-1+Math.max(0F,Math.min(1F,partialTicks)));
        return done>=AmbushGoal.LUNGE_TICKS?1F:done/AmbushGoal.LUNGE_TICKS;
    }
}
