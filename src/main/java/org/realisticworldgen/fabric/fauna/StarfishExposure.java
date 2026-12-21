package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;

import java.util.function.Predicate;

/** SF2-26. Two existing 40-tick intervals in air after confirmed immersion.
 *  A wall sprite can still be tracked from the rock side when the pool unloads. */
enum StarfishExposure {
    UNSEEN, WET, CURLED, DRYING, LOST;

    boolean curled() {return this==CURLED||this==DRYING;}

    StarfishExposure sample(LevelReader level,BlockPos cell,boolean wall,Predicate<BlockPos> wetAt) {
        if(this==LOST||wall&&!level.hasChunkAt(cell)) return this;
        if(wetAt.test(cell)) return WET;
        // Only inspect the same cell again when air could actually buy time.
        if((this==WET||this==CURLED)&&level.getBlockState(cell).isAir())
            return this==WET?CURLED:DRYING;
        return LOST;
    }
}
