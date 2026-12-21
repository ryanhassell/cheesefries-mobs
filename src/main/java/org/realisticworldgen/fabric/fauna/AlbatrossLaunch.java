package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Wildlife 50 #49. A short run over open water before climbing into the boat circuit. */
record AlbatrossLaunch(int boatId,int surfaceY,long start) {
    static final int RUN=20,STROKE=3;

    static boolean rising(double depth,int ticks) {
        return depth>.28&&ticks<12;
    }

    static boolean ready(boolean occupied,boolean undisturbed,double distanceSqr) {
        return occupied&&undisturbed&&distanceSqr>=7*7&&distanceSqr<=32*32;
    }

    // Of the two ordinary tangents, favour the one facing into the breeze. Keep the
    // original coin toss in calm water (including Wildlife with no weather service).
    static int side(Vec3 outward,Vec3 wind,int original) {
        double cross=outward.x*wind.z-outward.z*wind.x;
        return Math.abs(cross)<.5?original:cross>0?-1:1;
    }

    /** The feet stay just below the surface until the last kick. A replacement boat,
     * a missing tick, a shove or a sudden change of depth hands back to normal flight. */
    Vec3 step(LevelReader level,Vec3 feet,Vec3 course,int id,int age,long now) {
        if(boatId!=id||age<1||age>RUN||now-start!=age-1
                ||feet.y<surfaceY+8D/9-.28-1e-6||feet.y>surfaceY+.93)return null;
        Vec3 ahead=feet.add(course.scale(1.5));
        // Include the wings, the next stride and the collision iterator's neighbour ring.
        var lo=BlockPos.containing(Math.min(feet.x,ahead.x)-3,surfaceY-1,Math.min(feet.z,ahead.z)-3);
        var hi=BlockPos.containing(Math.max(feet.x,ahead.x)+3,surfaceY+4,Math.max(feet.z,ahead.z)+3);
        if(!level.hasChunksAt(lo,hi))return null;
        // The endpoints can straddle a dry or shallow column. Include the inside
        // corners of diagonal strides too (at most 3 x 3, only while running).
        for(var p:BlockPos.betweenClosed(BlockPos.containing(feet.x,surfaceY,feet.z),
                BlockPos.containing(ahead.x,surfaceY,ahead.z))) {
            if(!source(level,p)||!source(level,p.below())||!level.getBlockState(p.above()).isAir())return null;
        }
        double speed=.055+.012*age;
        double rise=age>=RUN-1?.14:Math.clamp((surfaceY+.61-feet.y)*.42,-.055,.11);
        return course.scale(speed).add(0,rise,0);
    }

    private static boolean source(LevelReader level,BlockPos p) {
        var state=level.getBlockState(p);
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }

    static AABB sweep(AABB body,Vec3 course) {
        return body.inflate(1.3,0,1.3).expandTowards(course.scale(1.5)).expandTowards(0,2.4,0);
    }
}
