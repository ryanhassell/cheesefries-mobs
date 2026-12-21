package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Orca.Work;

/** A short belly rub on submerged pebbles in the path of an ordinary swim.
 * Never steers, changes a block or borrows the mother's swim order. */
final class OrcaGravelRub {
    static final int CHECK=20,LENGTH=36,REST=900;
    private int next,start,last,bed;
    private boolean active,young;

    boolean due(int now) {return active||now>=next;}
    void reset() {active=false;next=0;}

    static float ease(float pressure,Work work,float phase) {
        float target=work==Work.GRAVEL_RUB?Math.clamp((1-phase)*5,0,1):0;
        return Mth.approach(pressure,target,work==Work.GRAVEL_RUB?.14F:.2F);
    }

    static boolean beside(Vec3 feet,Vec3 mother,float yaw,float calfYaw,int flank) {
        var axis=Vec3.directionFromRotation(0,yaw);
        var d=feet.subtract(mother);
        double across=flank*(d.x*axis.z-d.z*axis.x);
        double behind=-d.dot(axis);
        return Math.abs(Mth.wrapDegrees(calfYaw-yaw))<6&&Math.abs(d.y)<.6
                &&across>=3.2&&across<=4&&behind>=1&&behind<=2.9;
    }

    private float stop() {active=false;return -1;}

    float step(LevelReader sea,int now,Work work,boolean safe,boolean calf,Vec3 feet,float yaw,Vec3 velocity) {
        if(active) {
            if(work!=Work.GRAVEL_RUB||last+1!=now||calf!=young||now-start>=LENGTH)return stop();
        } else {
            if(now<next)return -1;
            next=now+CHECK;
            if(work!=Work.CRUISE)return -1;
        }
        if(!safe)return stop();
        double size=calf?.5:1;
        int floor=Mth.floor(feet.y);
        if(feet.y-floor>.22*size||active&&floor!=bed)return stop();
        var f=Vec3.directionFromRotation(0,yaw);
        double speed=f.dot(velocity);
        if(speed<.035||speed>.26||Math.abs(velocity.y)>.018*size
                ||Math.abs(velocity.x*f.z-velocity.z*f.x)>.035)return stop();
        if(!clear(sea,feet,f,velocity,size,floor))return stop();
        if(!active) {
            active=true;
            young=calf;
            bed=floor;
            start=now;
            next=now+REST;
        }
        last=now;
        return (now-start)/(float)LENGTH;
    }

    private static boolean clear(LevelReader sea,Vec3 feet,Vec3 f,Vec3 drift,double size,int floor) {
        // The normal box is shorter than the nose, beating tail and folded paddles.
        var reach=new AABB(feet.subtract(f.scale(5.3*size)),feet.add(f.scale(3.45*size)))
                .inflate(Math.abs(f.z)*2.5*size,0,Math.abs(f.x)*2.5*size).expandTowards(drift.x,0,drift.z);
        var low=BlockPos.containing(reach.minX,floor,reach.minZ);
        var high=BlockPos.containing(reach.maxX,feet.y+4.1*size,reach.maxZ);
        if(!sea.hasChunksAt(low,high))return false;
        if(!gravel(sea,feet,f,size,floor))return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var block=sea.getBlockState(p);
            if(!block.is(Blocks.WATER)||!block.getFluidState().isSource())return false;
        }
        return true;
    }

    private static boolean gravel(LevelReader sea,Vec3 feet,Vec3 f,double size,int floor) {
        // Cover both edges of the rocking midsection. A single pebble strip
        // above a drop is too narrow even if all three centre points touch.
        var centre=BlockPos.containing(feet.x,floor-1,feet.z);
        if(!sea.getBlockState(centre).is(Blocks.GRAVEL))return false;
        double dx=(.9*Math.abs(f.z)+1.95*Math.abs(f.x))*size;
        double dz=(.9*Math.abs(f.x)+1.95*Math.abs(f.z))*size;
        var lo=BlockPos.containing(feet.x-dx,floor-1,feet.z-dz);
        var hi=BlockPos.containing(feet.x+dx,floor-1,feet.z+dz);
        for(var p:BlockPos.betweenClosed(lo,hi))
            if(!p.equals(centre)&&!sea.getBlockState(p).is(Blocks.GRAVEL))return false;
        return true;
    }
}
