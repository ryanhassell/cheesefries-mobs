package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/** A walking isopod feels for the bottom at a submerged step. Only the
 * client needs to know, and a probe never steers the animal off the lip. */
final class IsopodEdge {
    private static final int RIGHT=1,LEFT=2;
    private int sides,ticks,cooldown;
    private float right,left,oldRight,oldLeft;

    void tick(LevelReader sea,Vec3 feet,float yaw,int phase,boolean free) {
        oldRight=right;
        oldLeft=left;
        if(cooldown>0)cooldown--;
        if(!free) {
            sides=0;
            right=left=0;
            return;
        }
        if(phase%5==0&&(sides!=0||cooldown==0)) {
            int rim=overhang(sea,feet,yaw);
            if(sides!=0)sides&=rim;
            else if(rim!=0) {
                sides=rim;
                ticks=0;
                cooldown=100;
            }
        }
        right=ease(right,(sides&RIGHT)!=0);
        left=ease(left,(sides&LEFT)!=0&&(sides!=(LEFT|RIGHT)||ticks>=3));
        if(sides!=0&&++ticks>=20)sides=0;
    }

    private static float ease(float value,boolean reach) {
        return Math.clamp(value+(reach?.125F:-.125F),0,1);
    }

    float pose(boolean positiveX,float partialTicks) {
        return positiveX?Mth.lerp(partialTicks,oldRight,right):Mth.lerp(partialTicks,oldLeft,left);
    }

    private static int overhang(LevelReader sea,Vec3 feet,float yaw) {
        var at=BlockPos.containing(feet.x,feet.y+.025,feet.z);
        if(Math.abs(at.getY()-feet.y)>.02||!sea.hasChunkAt(at))return 0;
        var floor=at.below();
        if(!sea.getBlockState(floor).isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE,floor))return 0;
        // Model +X and -Z projected along the body yaw, just short of the
        // outstretched tips. A drop on one side only needs one feeler.
        float angle=yaw*Mth.DEG_TO_RAD;
        float sin=Mth.sin(angle),cos=Mth.cos(angle);
        double x=feet.x-.52*sin,z=feet.z+.52*cos;
        var right=BlockPos.containing(x+.32*cos,floor.getY(),z+.32*sin);
        var left=BlockPos.containing(x-.32*cos,floor.getY(),z-.32*sin);
        int mask=0;
        if(!floor.equals(right)&&sea.hasChunkAt(right)&&water(sea,right))mask|=RIGHT;
        if(!floor.equals(left)&&sea.hasChunkAt(left)&&water(sea,left))mask|=LEFT;
        if(mask==0)return 0;
        // Only near a drop, check the sweep of both antennae for obstructions.
        var low=BlockPos.containing(feet.x-.70,at.getY(),feet.z-.70);
        var high=BlockPos.containing(feet.x+.70,at.getY(),feet.z+.70);
        if(!sea.hasChunksAt(low,high))return 0;
        for(var p:BlockPos.betweenClosed(low,high))if(!water(sea,p))return 0;
        return mask;
    }

    private static boolean water(LevelReader sea,BlockPos pos) {
        var state=sea.getBlockState(pos);
        return state.getFluidState().is(Fluids.WATER)
                &&state.getCollisionShape(EmptyBlockGetter.INSTANCE,pos).isEmpty();
    }
}
