package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** RL-33. A visitor causes one tail stroke, not another every time the colony's alarm expires. */
final class BeaverWatch {
    static final int PERIOD=10,REARM=4;
    private int quiet=REARM;

    boolean seen(boolean close) {
        if(!close) {
            quiet=Math.min(REARM,quiet+1);
            return false;
        }
        boolean first=quiet==REARM;
        quiet=0;
        return first;
    }

    void heard() {quiet=0;}

    static boolean due(int tick,int id) {return (tick+id)%PERIOD==0;}

    static boolean encounter(double distanceSqr,boolean water,boolean free) {
        return water&&free&&distanceSqr<=25;
    }

    boolean visitor(Beaver beaver) {
        if(!due(beaver.tickCount,beaver.getId())||!beaver.isAlive()||beaver.isNoAi()||beaver.housed()
                ||beaver.isPassenger()||beaver.isVehicle()||beaver.mayBeLeashed()
                ||!(beaver.level() instanceof ServerLevel level)) return false;
        var box=beaver.getBoundingBox().inflate(5);
        for(var otter:level.getEntitiesOfClass(RiverOtter.class,box)) {
            if(!encounter(beaver.distanceToSqr(otter),beaver.isInWater()||otter.isInWater(),
                    otter.isAlive()&&!otter.isNoAi()&&!otter.isPassenger()&&!otter.isVehicle()
                    &&!otter.mayBeLeashed()&&!otter.housed()&&!otter.isInvisible())) continue;
            var a=BlockPos.containing(beaver.getEyePosition());
            var b=BlockPos.containing(otter.getEyePosition());
            if(level.hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b))&&beaver.hasLineOfSight(otter)) return seen(true);
        }
        return seen(false);
    }
}
