package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;

/** A temporary second ceiling in the same chamber. The solved exit route stays anchored at home. */
final class BatRefuge {
    static final int DISTANCE=8,TRAVEL=60,DUSK=12000;
    private long day=Long.MIN_VALUE,departed;
    private int disturbances;
    private Direction side;
    private boolean moving;

    boolean third(long clock) {
        long today=Math.floorDiv(clock,24000);
        if(day!=today) {
            day=today;
            disturbances=0;
            side=null;
        }
        if(disturbances>=3)return false;
        return ++disturbances==3;
    }

    void flush(Level level,BlockPos home,int count,int seed) {
        long clock=level.getDefaultClockTime();
        if(!third(clock)||Math.floorMod(clock,24000)>=DUSK-TRAVEL*2)return;
        for(int i=0;i<4;i++) {
            Direction dir=Direction.from2DDataValue((seed+i)&3);
            if(!suitable(level,home,dir,count))continue;
            side=dir;
            departed=level.getGameTime();
            return;
        }
    }

    // One bounded search on the third disturbance. Keep room for the 2.55-block flight circle.
    static boolean suitable(LevelReader level,BlockPos home,Direction dir,int count) {
        BlockPos target=home.relative(dir,DISTANCE);
        BlockPos lo=BlockPos.min(home,target).offset(-3,-1,-3);
        BlockPos hi=BlockPos.max(home,target).offset(3,1,3);
        if(lo.getY()<level.getMinY()||hi.getY()>level.getMaxY()||!level.hasChunksAt(lo,hi))return false;
        for(var p:BlockPos.betweenClosed(lo,hi))if(!level.getBlockState(p).isAir())return false;

        // CaveColonyRenderer hangs four bats per dry face within 18 Manhattan steps.
        int needed=(count+3)/4;
        var cell=new BlockPos.MutableBlockPos();
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++) {
            int limit=Math.min(15,19-Math.abs(x)-Math.abs(z));
            for(int h=2;h<=limit;h++) {
                cell.setWithOffset(target,x,h,z);
                if(cell.getY()>level.getMaxY())break;
                var ceiling=level.getBlockState(cell);
                if(ceiling.isAir())continue;
                if(h>=5&&ceiling.getFluidState().isEmpty()&&ceiling.isFaceSturdy(level,cell,Direction.DOWN)
                        &&level.getRawBrightness(cell.below(),0)==0&&--needed==0)return true;
                break;
            }
        }
        return false;
    }

    static double progress(long elapsed,int time) {
        double t=Math.clamp(Math.min(elapsed,DUSK-time)/(double)TRAVEL,0,1);
        return t*t*(3-2*t);
    }

    boolean returnDue(long clock) {
        return side!=null&&(Math.floorDiv(clock,24000)!=day||Math.floorMod(clock,24000)>=DUSK-TRAVEL);
    }
    boolean moving() {return moving;}

    Vec3 position(Level level,Vec3 home) {
        moving=false;
        if(side==null)return home;
        long clock=level.getDefaultClockTime();
        int time=Math.floorMod(clock,24000);
        if(day!=Math.floorDiv(clock,24000)||time>=DUSK)side=null;
        if(side==null)return home;
        double distance=DISTANCE*progress(level.getGameTime()-departed,time);
        Vec3 at=home.relative(side,distance);
        var cell=BlockPos.containing(at);
        if(!level.hasChunkAt(cell)||!level.getBlockState(cell).isAir()) {
            side=null;
            return home;
        }
        moving=distance<DISTANCE;
        return at;
    }
}
