package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.Year;

/** RL-25. A holt and its residents must agree on which part of the local day is for sleeping. */
enum OtterRhythm {
    ACTIVE, NIGHT, REST;

    static OtterRhythm at(Level level,BlockPos pos) {
        return local(level.getDefaultClockTime(),Seasons.localPhase(level,pos));
    }

    static OtterRhythm local(long clock,float phase) {
        return at(Year.withinDay(clock),Year.winter(phase)>.5F);
    }

    static OtterRhythm at(float time,boolean winter) {
        if(time>=.62F&&time<.92F) return winter?REST:NIGHT;
        // Keep the existing inclusive last tick of the midday holt window.
        if(!winter&&time>=RiverOtter.REST_FROM&&time<=RiverOtter.REST_TO) return REST;
        return ACTIVE;
    }

    /** Halve idle swimming opportunities at night, never throttle hunting, escape or breathing. */
    boolean cruise(int tick,int id) {
        return this!=NIGHT||Math.floorMod(tick+id,40)<20;
    }
}
