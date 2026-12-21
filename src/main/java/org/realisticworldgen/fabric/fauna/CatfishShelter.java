package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** SF-9. A short, level extension of an open daytime hole beneath a bank.
 *  Keep the original column for depth comparisons, even when the fish is under the roof. */
final class CatfishShelter {
    static final double ARRIVE=.12;
    private BlockPos cover;
    private long retry,deadline,recheck;
    private boolean resting;

    boolean active() {return cover!=null;}
    void stop() {cover=null;resting=false;}

    BlockPos surfaceColumn(LevelReader level,BlockPos hole,BlockPos here) {
        return active()&&level.hasChunkAt(hole)&&still(level.getBlockState(hole))?hole:here;
    }

    /** Only a settled fish tries the four sides, once per scan interval. No search during a glide. */
    BlockPos step(LevelReader level,BlockPos hole,Vec3 feet,float scale,long now,boolean settled,boolean calm) {
        if(!calm||scale>CatfishRules.NORMAL_MAX||Math.abs(feet.y-hole.getY())>.35) {
            stop();
            return null;
        }
        if(cover==null) {
            if(!settled||now<retry||distance(feet,hole)>Catfish.ARRIVE) return null;
            retry=now+CatfishRules.SCAN_EVERY;
            if(!level.hasChunkAt(hole)||!still(level.getBlockState(hole.above(2)))) return null;
            for(int n=1;n<=3;n++) for(var side:Direction.Plane.HORIZONTAL) {
                var end=hole.relative(side,n);
                if(!clear(level,hole,end)) continue;
                cover=end;
                deadline=now+100;
                return cover;
            }
            return null;
        }

        // Currents and pushes can move a fish out of the checked lane. Never steer it back through a wall.
        boolean arrived=distance(feet,cover)<=ARRIVE;
        if(!inside(feet,hole,cover)||(!arrived&&(resting||now>=deadline))) {
            stop();
            return null;
        }
        if(!resting||now>=recheck) {
            if(!clear(level,hole,cover)) {stop();return null;}
            recheck=now+40;
        }
        resting=arrived;
        return cover;
    }

    private static boolean inside(Vec3 p,BlockPos a,BlockPos b) {
        return p.x>=Math.min(a.getX(),b.getX())+.18&&p.x<=Math.max(a.getX(),b.getX())+.82
                &&p.z>=Math.min(a.getZ(),b.getZ())+.18&&p.z<=Math.max(a.getZ(),b.getZ())+.82;
    }

    private static boolean still(BlockState s) {return s.is(Blocks.WATER)&&s.getFluidState().isSource();}
    private static boolean bank(BlockState s) {
        return s.is(Blocks.DIRT)||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.MUD)||s.is(Blocks.CLAY)
                ||s.is(Blocks.STONE)||s.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }

    /** Check the swept body, tail and barbels, including space to turn. All probes stay in loaded columns. */
    private static boolean clear(LevelReader level,BlockPos hole,BlockPos end) {
        if(!level.hasChunkAt(end)||!bank(level.getBlockState(end.above(2)))) return false;
        for(var p:BlockPos.betweenClosed(hole,end)) {
            if(!level.hasChunkAt(p)) return false;
            var floor=level.getBlockState(p.below());
            if(!bank(floor)&&!floor.is(Blocks.SAND)&&!floor.is(Blocks.GRAVEL)) return false;
        }
        var low=new BlockPos(Math.min(hole.getX(),end.getX())-1,hole.getY(),Math.min(hole.getZ(),end.getZ())-1);
        var high=new BlockPos(Math.max(hole.getX(),end.getX())+1,hole.getY()+1,Math.max(hole.getZ(),end.getZ())+1);
        for(var p:BlockPos.betweenClosed(low,high)) {
            if(!level.hasChunkAt(p)||!still(level.getBlockState(p))) return false;
        }
        return true;
    }

    static double distance(Vec3 feet,BlockPos to) {
        return Math.hypot(to.getX()+.5-feet.x,to.getZ()+.5-feet.z);
    }

    static float turn(Vec3 feet,BlockPos to,float yaw) {
        float desired=(float)(Mth.atan2(to.getZ()+.5-feet.z,to.getX()+.5-feet.x)*Mth.RAD_TO_DEG)-90;
        return Mth.approachDegrees(yaw,desired,10);
    }

    /** Turn in place before pushing off, then brake over the last half block. */
    static Vec3 glide(Vec3 feet,BlockPos to,float yaw,float scale) {
        double dx=to.getX()+.5-feet.x,dz=to.getZ()+.5-feet.z,d=Math.hypot(dx,dz);
        if(d<=ARRIVE) return Vec3.ZERO;
        float desired=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90;
        double speed=Math.abs(Mth.wrapDegrees(desired-yaw))>12?0:Math.min(Catfish.CRUISE_SPEED,d*.16);
        return new Vec3(dx/d*speed,Catfish.vertical(to.getY()+Catfish.HOVER*scale,feet.y),dz/d*speed);
    }
}
