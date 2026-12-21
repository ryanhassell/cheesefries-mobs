package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** SF-11. A single flank dip on returning dry to a muddy pool. The ordinary
 * water tick still supplies all the moisture, even when this is interrupted. */
final class MudskipperBath {
    static final byte START=103,STOP=104;
    private static final int COOLDOWN=300,SETTLE_TICKS=4,WINDOW=80;
    private static final double REACH=.65; // includes the turning tail at any yaw
    private int wetTicks,still,left;
    private long next,previous;

    static boolean arrivedDry(boolean wet,boolean wasWet,int age,float moisture) {
        return wet&&!wasWet&&age>5&&moisture<=.85F;
    }

    boolean pending() {return wetTicks>0||left>0;}

    byte step(LevelReader level,long now,Vec3 feet,boolean arrivedDry,boolean calm,boolean settled) {
        if(!calm||(pending()&&now-previous!=1))return cancel();
        previous=now;
        if(left>0) {
            if(--left==0)return 0;
            return settled&&pool(level,feet)?0:cancel();
        }
        if(arrivedDry&&now>=next)wetTicks=1;
        else if(wetTicks==0||++wetTicks>WINDOW)return cancel();
        if(wetTicks<=Mudskipper.SLIDE_TICKS)return 0;
        still=settled?still+1:0;
        if(still<SETTLE_TICKS)return 0;
        wetTicks=still=0;
        if(!pool(level,feet))return 0;
        left=Mudskipper.BATH_TICKS;
        next=now+COOLDOWN;
        return START;
    }

    private byte cancel() {
        boolean active=left>0;
        wetTicks=still=left=0;
        return active?STOP:0;
    }

    static boolean pool(LevelReader level,Vec3 feet) {
        // Wet mud supports the feet 2/16 below the water cell. Muddy
        // mangrove roots are full height. Check the actual support shape.
        var water=BlockPos.containing(feet.add(0,.15,0));
        var low=BlockPos.containing(feet.x-REACH,water.getY(),feet.z-REACH);
        var high=BlockPos.containing(feet.x+REACH,water.getY(),feet.z+REACH);
        if(!level.hasChunksAt(low.below(),high.above())||!level.getBlockState(water.above()).isAir())return false;
        var bed=water.below();
        var mud=level.getBlockState(bed);
        if(!Mudskipper.onMud(mud))return false;
        double top=bed.getY()+mud.getCollisionShape(level,bed).max(Direction.Axis.Y);
        if(feet.y<top-1e-5||feet.y>top+.08)return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=level.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource())return false;
            if(feet.y<water.getY()) {
                var below=level.getBlockState(p.below());
                if(!below.is(Blocks.MUD)&&!below.is(Blocks.WATER))return false;
            }
        }
        return true;
    }
}
