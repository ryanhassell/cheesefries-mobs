package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The wake of a fish passing beside the burrow can stir the antennae.
 * The real strike always gets first pick and has its own clock. */
final class BobbitFeelers {
    static final double BITE_RADIUS_SQR=.41;
    static final byte RIGHT=103,LEFT=104,STOP=105;
    static final int DURATION=16;
    private long start=-80,last;
    private Vec3 origin;

    boolean active() {return origin!=null;}
    boolean ready(long now) {return !active()&&now-start>=80;}

    byte pass(LevelReader sea,long now,Vec3 feet,float yaw,Vec3 fish,Vec3 movement) {
        if(!ready(now))return 0;
        var to=fish.subtract(feet);
        double d2=to.horizontalDistanceSqr(),speed2=movement.horizontalDistanceSqr();
        if(d2<BITE_RADIUS_SQR||d2>1.1*1.1||to.y<0||to.y>.95||speed2<.035*.035)return 0;
        // At least half the speed must be across the burrow.
        double across=to.x*movement.z-to.z*movement.x;
        if(across*across<.25*d2*speed2)return 0;
        double radians=Math.toRadians(yaw);
        double side=to.x*Math.cos(radians)+to.z*Math.sin(radians);
        if(Math.abs(side)<.12||!clear(sea,feet))return 0;
        boolean connected=BlockGetter.traverseBlocks(feet.add(0,.15,0),fish.add(0,.03,0),sea,(level,p)->
                level.hasChunkAt(p)&&level.getBlockState(p).is(Blocks.WATER)?null:Boolean.FALSE,level->true);
        if(!connected)return 0;
        origin=feet;
        start=last=now;
        return side>0?RIGHT:LEFT;
    }

    byte update(LevelReader sea,long now,Vec3 feet,boolean calm) {
        if(!active())return 0;
        if(!calm||now<last||now-last>1||feet.distanceToSqr(origin)>.02*.02||!clear(sea,feet)) {
            origin=null;
            return STOP;
        }
        last=now;
        if(now-start>=DURATION)origin=null;
        return 0;
    }

    private static boolean clear(LevelReader sea,Vec3 feet) {
        var low=BlockPos.containing(feet.add(-.46,0,-.46));
        var high=BlockPos.containing(feet.add(.46,.45,.46));
        if(feet.y-low.getY()>.001||!sea.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high))
            if(!sea.getBlockState(p).is(Blocks.WATER))return false;
        return true;
    }
}
