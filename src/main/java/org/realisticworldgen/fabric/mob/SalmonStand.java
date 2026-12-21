package org.realisticworldgen.fabric.mob;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.SalmonRunHotspots;

/** RL-33. One preferred wading spot from the fishing goal's existing survey. No new leap events. */
final class SalmonStand {
    private SalmonStand() {}
    static final int LIMIT=8;
    private static final int RANGE=FishTheShallowsGoal.STATION_RANGE;
    private static final double REACH=FishTheShallowsGoal.REACH;
    record Fish(Vec3 feet,double speedSqr) {}

    /** On an ordinary river use a moving wild pair at fast water, as the leap recorder needs a planet.
     *  On a planet even a recent leap cluster must still have a salmon in it. */
    static BlockPos find(LevelReader river,long now,Vec3 here,boolean ordinary,List<Fish> fish,
                         Predicate<BlockPos> avoided,Predicate<BlockPos> reachable) {
        if(fish.isEmpty()||ordinary&&fish.size()<2) return null;
        var from=BlockPos.containing(here);
        var leap=ordinary?null:SalmonRunHotspots.nearest(river,now,from,RANGE);
        if(!ordinary&&(leap==null||!water(river,leap))) return null;
        var focus=ordinary?here:Vec3.atCenterOf(leap);
        Fish pick=null;
        double best=Double.POSITIVE_INFINITY;
        for(var s:fish) {
            double d=focus.distanceToSqr(s.feet);
            if(d>=best||here.distanceToSqr(s.feet)>RANGE*RANGE) continue;
            if(ordinary) {
                if(!(s.speedSqr>=.025*.025)||!paired(river,here,s,fish)) continue;
            } else if(d>SalmonRunHotspots.POOL*SalmonRunHotspots.POOL) continue;
            if(!surface(river,s.feet)) continue;
            pick=s;
            best=d;
        }
        if(pick==null) return null;
        var pool=BlockPos.containing(pick.feet);
        if(ordinary&&(!flowing(river,pool)||!clear(river,here.add(0,.95,0),pick.feet.add(0,.1,0)))) return null;
        // Prefer the closest shallow shelf to the leaps. Stay beside the fish, not on top of it.
        BlockPos stand=null;
        double distance=Double.POSITIVE_INFINITY;
        for(var p:BlockPos.betweenClosed(pool.offset(-2,0,-2),pool.offset(2,0,2))) {
            var foot=Vec3.atBottomCenterOf(p);
            double swipe=foot.distanceToSqr(pick.feet);
            if(p.equals(pool)||swipe>=REACH*REACH||foot.distanceToSqr(here)>RANGE*RANGE) continue;
            double score=ordinary?swipe:p.distSqr(leap);
            if(score>distance||score==distance&&stand!=null&&from.distSqr(p)>=from.distSqr(stand)) continue;
            if(avoided.test(p)||!water(river,p)||river.getFluidState(p).isFalling()
                    ||!river.getBlockState(p.above()).isAir()||!river.getBlockState(p.below()).isSolid()) continue;
            if(!clear(river,foot.add(0,.85,0),pick.feet.add(0,.1,0))) continue;
            stand=p.immutable();
            distance=score;
        }
        return stand!=null&&reachable.test(stand)?stand:null;
    }

    /** A shoal in a lake is not a run. Look only at the fish and the adjoining riffle or spill. */
    private static boolean flowing(LevelReader river,BlockPos pool) {
        for(var p:BlockPos.betweenClosed(pool.offset(-1,0,-1),pool.offset(1,1,1)))
            if(water(river,p)&&!river.getFluidState(p).isSource()) return true;
        return false;
    }

    private static boolean paired(LevelReader river,Vec3 here,Fish one,List<Fish> all) {
        for(var other:all) if(one!=other&&one.feet.distanceToSqr(other.feet)<=9
                &&here.distanceToSqr(other.feet)<=RANGE*RANGE&&surface(river,other.feet)) return true;
        return false;
    }

    private static boolean water(LevelReader river,BlockPos pos) {
        return river.hasChunkAt(pos)&&river.getBlockState(pos).is(Blocks.WATER);
    }

    private static boolean surface(LevelReader river,Vec3 feet) {
        var at=BlockPos.containing(feet);
        return water(river,at)&&river.getBlockState(at.above()).isAir();
    }

    private static boolean clear(LevelReader river,Vec3 from,Vec3 to) {
        return BlockGetter.traverseBlocks(from,to,river,(r,p)->{
            if(!r.hasChunkAt(p)) return Boolean.FALSE;
            var state=r.getBlockState(p);
            return state.isAir()||state.is(Blocks.WATER)?null:Boolean.FALSE;
        },r->true);
    }
}
