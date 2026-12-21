package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** One brief chance to shake after a wade. Never saved or used to find a route. */
final class CassowaryDrying {
    static final int DURATION=22;
    private long lastWet=-1,readyAt;
    private int wading;
    private BlockPos water;

    void observe(long now,BlockPos wetFeet) {
        if(wetFeet==null) {
            wading=0;
            if(now-lastWet>100)water=null;
            return;
        }
        if(now<readyAt)return;
        wading=now==lastWet+1?Math.min(8,wading+1):1;
        lastWet=now;
        water=wading==8?wetFeet.immutable():null;
    }

    boolean nearBank(long now,BlockPos feet) {
        return water!=null&&now>lastWet&&now-lastWet<=100&&water.distSqr(feet)<=25
                &&Math.abs(water.getY()-feet.getY())<=1;
    }

    void begin(long now) {
        water=null;
        wading=0;
        readyAt=now+400;
    }

    static boolean clearBank(Level level,BlockPos feet,double x,double z,boolean chick) {
        BlockPos below=feet.below();
        if(!level.isLoaded(below))return false;
        var floor=level.getBlockState(below);
        if(!(floor.is(Blocks.GRASS_BLOCK)||floor.is(Blocks.DIRT)||floor.is(Blocks.COARSE_DIRT)
                ||floor.is(Blocks.ROOTED_DIRT)||floor.is(Blocks.MOSS_BLOCK)||floor.is(Blocks.SAND)
                ||floor.is(Blocks.GRAVEL)||floor.is(Blocks.CLAY)))return false;
        // Leave room for the bill to sweep even when standing right beside a wall.
        double radius=chick?.76:1.2;
        var at=new BlockPos.MutableBlockPos();
        for(int i=Mth.floor(x-radius);i<=Mth.floor(x+radius);i++)
            for(int k=Mth.floor(z-radius);k<=Mth.floor(z+radius);k++) {
                at.set(i,feet.getY(),k);
                if(!level.isLoaded(at))return false;
                // The chick reaches into a second block. A settling adult's casque can just enter a third.
                for(int dy=0;dy<(chick?2:3);dy++) {
                    var state=level.getBlockState(at.setY(feet.getY()+dy));
                    if(!state.isAir()&&!state.is(Blocks.SHORT_GRASS)&&!state.is(Blocks.FERN)
                            &&!(dy==0&&!at.equals(feet)&&state.is(Blocks.WATER)))return false;
                }
            }
        return true;
    }
}
