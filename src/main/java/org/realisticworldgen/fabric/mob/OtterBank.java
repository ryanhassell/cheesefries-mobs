package org.realisticworldgen.fabric.mob;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.PathfinderMob;

/** Shared limits for returning to a river bank or working the soil there. */
final class OtterBank {
    private OtterBank() {}

    static boolean mayAlter(boolean stocked,boolean griefing) {return !stocked&&griefing;}

    static boolean free(PathfinderMob mob) {
        return mob.isAlive()&&independent(mob.mayBeLeashed(),mob.isPassenger(),mob.isVehicle());
    }

    static boolean independent(boolean leashed,boolean passenger,boolean carryingRider) {
        return !leashed&&!passenger&&!carryingRider;
    }

    static boolean turf(BlockState state) {
        return state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS)
                ||state.is(Blocks.FERN)||state.is(Blocks.LARGE_FERN);
    }

    /** Give higher priority activities a chance after a long failed approach. */
    static final class Approach {
        private int started,attempt;

        void begin(int now) {started=attempt=now;}
        boolean expired(int now) {return now-started>=400;}
        boolean tryPath(int now) {
            if(now<attempt||expired(now)) return false;
            attempt=now+20;
            return true;
        }
    }
}
