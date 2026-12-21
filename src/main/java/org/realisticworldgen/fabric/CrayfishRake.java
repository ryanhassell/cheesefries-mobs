package org.realisticworldgen.fabric;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/** CF-2. Local timing only. A missed stroke is never made up after losing footing. */
final class CrayfishRake {
    static final int LENGTH=40;
    private int next=60,elapsed=LENGTH;

    boolean ready(int now) {return now>=next;}
    void begin(int now,int jitter) {
        next=now+60+jitter; // 3-6 seconds between starts, including the two-second bout
        elapsed=0;
    }
    boolean active() {return elapsed<LENGTH;}
    void cancel() {elapsed=LENGTH;}
    int stroke(boolean settled) {
        if(!settled) cancel();
        if(!active()) return 0;
        elapsed++;
        return elapsed==10?1:elapsed==30?-1:0;
    }

    /** The rig's hand_right is at positive model X, east after the living renderer's yaw-zero flip. */
    static Vec3 contact(Vec3 feet,float yaw,int side) {
        Vec3 forward=Vec3.directionFromRotation(0,yaw);
        return feet.add(.33*forward.x+.08*side*forward.z,.04,.33*forward.z-.08*side*forward.x);
    }

    /** Only the column under this claw. Mud stands two pixels below the top of its cell. */
    static BlockState bed(LevelReader level,Vec3 point,Predicate<BlockState> diggable) {
        BlockPos water=BlockPos.containing(point.x,point.y+.125,point.z);
        if(!level.hasChunkAt(water)) return null;
        var wet=level.getBlockState(water);
        if(!wet.getFluidState().is(Fluids.WATER)||!wet.getCollisionShape(level,water).isEmpty()) return null;
        var floor=level.getBlockState(water.below());
        double height=water.getY()-(floor.is(Blocks.MUD)?.125:0);
        return Math.abs(point.y-height-.04)<.01&&diggable.test(floor)?floor:null;
    }
}
