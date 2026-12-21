package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A basking sunfish tips its snout toward a quiet diver. Never change
 * the swim controller, the ordinary four-block alarm or the bask clock. */
final class SunfishScull {
    static final byte RIGHT=103,LEFT=104,STOP=105;
    private static final int WATCH=10;
    private UUID viewer;
    private Vec3 origin,anchor,previous;
    private long next,last;
    private int ticks;

    UUID viewer() {return viewer;}
    boolean due(long now,int id,int still) {
        return viewer!=null||still>=62&&still<=124&&now>=next&&Math.floorMod(now+id,12)==0;
    }

    static boolean basking(int display,int still,int rest,Vec3 movement) {
        return display==100&&still>=62&&rest==0&&movement.lengthSqr()<.02*.02;
    }

    static boolean watching(Vec3 feet,float yaw,Vec3 eye,Vec3 look) {
        var delta=eye.subtract(feet.add(0,.68,0));
        double d2=delta.lengthSqr();
        return delta.y<-.18&&delta.y>=-2.75&&delta.horizontalDistanceSqr()>4*4&&d2<=6.5*6.5
                &&Vec3.directionFromRotation(0,yaw).dot(delta)>.4*Math.sqrt(delta.horizontalDistanceSqr())
                &&look.dot(delta)<-.8*Math.sqrt(d2);
    }

    byte step(LevelReader sea,long now,Vec3 feet,float yaw,UUID diver,Vec3 eye) {
        if(diver==null)return clear();
        if(viewer==null) {
            if(now<next)return 0;
            viewer=diver;
            origin=feet;
            anchor=eye;
        } else if(!viewer.equals(diver)||now-last!=1||origin.distanceToSqr(feet)>.16*.16
                ||previous.distanceToSqr(eye)>.055*.055
                // A resting swimmer can sink gently while watching.
                ||anchor.subtract(eye).horizontalDistanceSqr()>.32*.32||Math.abs(anchor.y-eye.y)>1)return clear();

        previous=eye;
        last=now;
        if(ticks<WATCH-1) {ticks++;return 0;}
        if(ticks>=WATCH+Sunfish.SCULL_TICKS-1) {
            clear();
            return 0;
        }
        if(!room(sea,feet,eye))return clear();
        if(++ticks!=WATCH)return 0;
        next=now+240;
        double a=Math.toRadians(yaw);
        return (eye.x-feet.x)*Math.cos(a)+(eye.z-feet.z)*Math.sin(a)>=0?RIGHT:LEFT;
    }

    private byte clear() {
        boolean started=ticks>=WATCH;
        viewer=null;
        ticks=0;
        return started?STOP:0;
    }

    private static boolean water(LevelReader sea,BlockPos p) {
        if(!sea.hasChunkAt(p))return false;
        var state=sea.getBlockState(p);
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }

    private static boolean room(LevelReader sea,Vec3 feet,Vec3 eye) {
        int surface=(int)Math.floor(feet.y+1.5);
        if(Math.abs(surface-1.06-feet.y)>.18)return false;
        if(!roomToRoll(sea,feet,surface))return false;
        return BlockGetter.traverseBlocks(feet.add(0,.68,0),eye,sea,(level,p)->
                water(level,p)?null:Boolean.FALSE,level->true);
    }

    // The ordinary roll and the scull both need the corners clear at any yaw.
    static boolean roomToRoll(LevelReader sea,Vec3 feet,int surface) {
        var low=BlockPos.containing(feet.x-1.6,surface,feet.z-1.6);
        var high=BlockPos.containing(feet.x+1.6,surface,feet.z+1.6);
        if(!sea.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            if(!sea.getBlockState(p).isAir()||!sea.getBlockState(p.above()).isAir())return false;
            for(int dy=1;dy<=2;dy++) {
                var state=sea.getBlockState(p.below(dy));
                if(!state.is(Blocks.WATER)||!state.getFluidState().isSource())return false;
            }
        }
        return true;
    }
}
