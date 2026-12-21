package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A short, level peel away from a cuttlefish's ink. Only exists on a repelled bite. */
final class ReefInkTurn {
    static final int TICKS=10;
    private final long started;
    private final float yaw;
    private final int side;

    private ReefInkTurn(long now,float yaw,int side) {
        this.started=now;
        this.yaw=yaw;
        this.side=side;
    }

    static ReefInkTurn begin(LevelReader water,AABB body,Vec3 toInk,float yaw,long now) {
        // Turn away from an off-centre cloud. Either side works for a head-on miss.
        int away=Vec3.directionFromRotation(0,yaw+90).dot(toInk)>0?-1:1;
        if(open(water,body,yaw+away*55))return new ReefInkTurn(now,yaw,away);
        if(open(water,body,yaw-away*55))return new ReefInkTurn(now,yaw,-away);
        return null;
    }

    boolean active(long now) {return now>=started&&now-started<TICKS;}

    float bearing(long now) {
        double t=Math.clamp((now-started+1)/(double)TICKS,0,1);
        return yaw+side*(float)(64*t*t*(3-2*t));
    }

    Vec3 step(LevelReader water,AABB body,long now) {
        if(!active(now)||!open(water,body,bearing(now)))return null;
        // Bleed off the lunge, easing back towards cruise speed.
        return Vec3.directionFromRotation(0,bearing(now)).scale(.14-.009*(now-started));
    }

    private static boolean open(LevelReader water,AABB body,float heading) {
        var sweep=body.inflate(.05,0,.05).expandTowards(Vec3.directionFromRotation(0,heading).scale(.75));
        for(var p:BlockPos.betweenClosed(BlockPos.containing(sweep.minX,sweep.minY,sweep.minZ),
                BlockPos.containing(sweep.maxX,sweep.maxY,sweep.maxZ))) {
            if(!water.hasChunkAt(p))return false;
            var state=water.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource())return false;
        }
        return true;
    }
}
