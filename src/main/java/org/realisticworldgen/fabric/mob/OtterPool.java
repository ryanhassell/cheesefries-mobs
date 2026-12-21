package org.realisticworldgen.fabric.mob;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import org.realisticworldgen.fabric.SalmonRunHotspots;
import org.realisticworldgen.fabric.mob.SalmonStation.Motion;

/** One hungry otter's choice among the same fish, crayfish and other fair prey it can already take.
 *  Bonuses are in squared blocks, so a fish resting right behind the nearest one can win, but not
 *  one across the river. No preference is retained across searches. */
final class OtterPool<T> {
    private final Object river;
    private final long now;
    private final BlockPos from;
    private boolean checked;
    private BlockPos leap;
    private T nearest,preferred;
    private double closest=ChaseFishGoal.RANGE*ChaseFishGoal.RANGE;
    private double score=closest;

    OtterPool(Object river,long now,BlockPos from) {
        this.river=river;
        this.now=now;
        this.from=from;
    }

    static Motion motion(Object fish) {
        return fish instanceof SalmonStation station?station.realisticWorldgen$station():Motion.NONE;
    }

    void consider(T prey,double distanceSqr,BlockPos pos,Motion motion) {
        if(!(distanceSqr<ChaseFishGoal.RANGE*ChaseFishGoal.RANGE)) return;
        if(distanceSqr<closest) {
            closest=distanceSqr;
            nearest=prey;
        }
        double cost=distanceSqr;
        if(motion!=Motion.NONE) {
            if(motion==Motion.HOLD) cost-=6;
            // Consult the bounded, level-local leap history at most once per hunt, only for an active run.
            if(!checked) {
                checked=true;
                leap=SalmonRunHotspots.nearest(river,now,from,ChaseFishGoal.RANGE+SalmonRunHotspots.POOL);
            }
            if(leap!=null&&leap.distSqr(pos)<=SalmonRunHotspots.POOL*SalmonRunHotspots.POOL) cost-=4;
        }
        if(cost<score||cost==score&&prey==nearest) {
            score=cost;
            preferred=prey;
        }
    }

    T pick(Predicate<T> visible) {
        return preferred!=nearest&&visible.test(preferred)?preferred:nearest;
    }

    /** Guard the optional eye ray, including either side of exact block boundaries. */
    static boolean loaded(LevelReader level,BlockPos from,BlockPos to) {
        return level.hasChunksAt(new BlockPos(Math.min(from.getX(),to.getX())-1,from.getY(),Math.min(from.getZ(),to.getZ())-1),
                new BlockPos(Math.max(from.getX(),to.getX())+1,to.getY(),Math.max(from.getZ(),to.getZ())+1));
    }
}
