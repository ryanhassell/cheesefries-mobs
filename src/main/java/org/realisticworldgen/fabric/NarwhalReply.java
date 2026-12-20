package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One answer to an existing whistle. No entity reference or saved appointment. */
record NarwhalReply(int caller,int heardAt,int calledAt,int side) {
    // Even the longest of the three pod whistles finishes before the answer.
    static final int DELAY=16,END=28;

    static boolean dueSoon(int untilCall) {
        return untilCall>END&&untilCall<=Narwhal.POD_EVERY/2;
    }

    /** 1 is the whale's left at yaw zero (+X). Don't sweep the tusk at a close neighbour
     * or turn the head backwards to follow one directly astern. */
    static int side(Vec3 forward,Vec3 delta) {
        double d=delta.horizontalDistanceSqr();
        if(d<3.5*3.5||d>14*14||Math.abs(delta.y)>4||delta.dot(forward)<-.45*Math.sqrt(d)) return 0;
        double across=delta.x*forward.z-delta.z*forward.x;
        return across>=1.8?1:across<=-1.8?-1:0;
    }

    enum Cue {STOP,LISTEN,WHISTLE}

    /** Give the two tick orders one tick of slack, but never resume a delayed answer. */
    Cue cue(int listenerTick,int callerTick) {
        int age=listenerTick-heardAt;
        if(age<0||age>=END||Math.abs(callerTick-calledAt-age)>1) return Cue.STOP;
        return age==DELAY?Cue.WHISTLE:Cue.LISTEN;
    }

    static float turn(float previous,Narwhal.Work work) {
        int sign=work==Narwhal.Work.ANSWER_LEFT?1:work==Narwhal.Work.ANSWER_RIGHT?-1:0;
        return previous+Math.clamp(sign-previous,-.10F,.10F);
    }

    /** Check only the forward part of the rig that swings out. */
    static AABB sweep(Vec3 feet,Vec3 forward,boolean tusked) {
        var pivot=feet.add(0,.56,0);
        double reach=tusked?1.32:1;
        return new AABB(pivot,pivot.add(forward.scale(tusked?3.45:1.6))).inflate(reach,.7,reach);
    }
    static boolean clear(LevelReader level,AABB area,Vec3 caller) {
        // Include both ends of the line of sight even when the caller is west or north.
        var span=area.minmax(new AABB(caller,caller).inflate(1));
        if(!level.hasChunksAt(BlockPos.containing(span.minX,span.minY,span.minZ),
                BlockPos.containing(span.maxX,span.maxY,span.maxZ))) return false;
        var lo=BlockPos.containing(area.minX,area.minY,area.minZ);
        var hi=BlockPos.containing(area.maxX,area.maxY,area.maxZ);
        for(var p:BlockPos.betweenClosed(lo,hi)) if(!level.getBlockState(p).is(Blocks.WATER)) return false;
        return true;
    }
}
