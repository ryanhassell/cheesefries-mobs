package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

/** A short, level walk to a leafy roof. A tiger's bed never replaces its kept scratching tree. */
final class TigerDayBed {
    static final int RANGE=4, WALK_LIMIT=80, SLEEP_AFTER=100, LENGTH=1300;
    enum Phase { APPROACH, REST, SLEEP, END }

    final BlockPos cell;
    final boolean covered;
    private final int began;
    private int downAt=-1;

    private TigerDayBed(BlockPos cell,boolean covered,int tick) {
        this.cell=cell;
        this.covered=covered;
        began=tick;
    }

    static TigerDayBed choose(BlockPos here,boolean cub,Predicate<BlockPos> clear,Predicate<BlockPos> shade,
            Spots.Claims claims,UUID who,RandomSource random,long now,int tick) {
        if(!clear.test(here))return null;
        boolean home=shade.test(here);
        if(home&&claims.claim(here,LooseSpots.BED,who,1,now))return new TigerDayBed(here,true,tick);
        // A cub can nap where it stands. Following its parent owns all travel.
        if(!cub) {
            var beds=new ArrayList<BlockPos>();
            for(var dir:Direction.Plane.HORIZONTAL) {
                for(int step=1;step<=RANGE;step++) {
                    var p=here.relative(dir,step);
                    if(!clear.test(p))break;
                    if(shade.test(p))beds.add(p);
                }
            }
            var bed=LooseSpots.pickClaimed(random,beds,claims,LooseSpots.BED,1,who,
                    p->-Math.sqrt(p.distSqr(here)),LooseSpots.NEAR_TEMP,now);
            if(bed!=null)return new TigerDayBed(bed,true,tick);
        }
        return !home&&claims.claim(here,LooseSpots.BED,who,1,now)?new TigerDayBed(here,false,tick):null;
    }

    boolean clearFrom(BlockPos from,Predicate<BlockPos> clear,Predicate<BlockPos> shade) {
        if(from.getY()!=cell.getY()||from.distManhattan(cell)>RANGE
                ||from.getX()!=cell.getX()&&from.getZ()!=cell.getZ())return false;
        for(var p:BlockPos.betweenClosed(from,cell))if(!clear.test(p))return false;
        return !covered||shade.test(cell);
    }

    Phase advance(int tick,boolean safe,boolean here) {
        if(!safe)return Phase.END;
        if(downAt<0) {
            if(tick-began>=WALK_LIMIT)return Phase.END;
            if(!here)return Phase.APPROACH;
            downAt=tick;
        }
        if(!here||tick-downAt>=LENGTH)return Phase.END;
        return tick-downAt>SLEEP_AFTER?Phase.SLEEP:Phase.REST;
    }
}
