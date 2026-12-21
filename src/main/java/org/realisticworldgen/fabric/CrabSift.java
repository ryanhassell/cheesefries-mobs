package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/** Local tideline animation. A stationary crab sifts a pinch of wet sand
 * and carries it to its mouth. No block or food item changes hands. */
final class CrabSift {
    private static final int DURATION=36;
    private int age,cooldown;

    void tick(LevelReader shore,Vec3 feet,float yaw,int phase,boolean calm) {
        if(cooldown>0)cooldown--;
        if(!calm) {
            age=0;
        } else if(age!=0) {
            if(++age>DURATION||age%4==0&&!wetSand(shore,feet,yaw))age=0;
        } else if(cooldown==0&&phase%20==0&&wetSand(shore,feet,yaw)) {
            age=1;
            cooldown=180+Math.floorMod(phase/20,5)*20;
        }
    }

    float time(float partialTicks) {return age==0?0:age-1+partialTicks;}

    static boolean wetSand(LevelReader shore,Vec3 feet,float yaw) {
        var at=BlockPos.containing(feet.x,feet.y+.02,feet.z);
        if(Math.abs(feet.y-at.getY())>.015||!shore.hasChunkAt(at)||!sand(shore,at.below()))return false;
        // The cutter touches the bed about 3.3 texels left and 4.9 ahead.
        float sin=Mth.sin(yaw*Mth.DEG_TO_RAD),cos=Mth.cos(yaw*Mth.DEG_TO_RAD);
        var pinch=BlockPos.containing(feet.x-.21*cos-.31*sin,at.getY()-1,feet.z-.21*sin+.31*cos);
        if(!at.below().equals(pinch)&&(!shore.hasChunkAt(pinch)||!sand(shore,pinch)))return false;
        boolean wet=false;
        for(var direction:Direction.Plane.HORIZONTAL) {
            var neighbour=pinch.relative(direction);
            if(!shore.hasChunkAt(neighbour))continue;
            var state=shore.getBlockState(neighbour);
            if(state.getFluidState().is(Fluids.WATER)
                    &&state.getCollisionShape(EmptyBlockGetter.INSTANCE,neighbour).isEmpty()) {
                wet=true;
                break;
            }
        }
        if(!wet)return false;
        var low=BlockPos.containing(feet.x-.55,at.getY(),feet.z-.55);
        var high=BlockPos.containing(feet.x+.55,at.getY(),feet.z+.55);
        if(!shore.hasChunksAt(low,high))return false;
        for(var pos:BlockPos.betweenClosed(low,high)) {
            var state=shore.getBlockState(pos);
            if(!state.getFluidState().isEmpty()||!state.getCollisionShape(EmptyBlockGetter.INSTANCE,pos).isEmpty())return false;
        }
        return true;
    }

    private static boolean sand(LevelReader shore,BlockPos at) {
        var state=shore.getBlockState(at);
        return state.is(Blocks.SAND)||state.is(Blocks.RED_SAND);
    }
}
