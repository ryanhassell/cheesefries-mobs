package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A pause within the existing cover visit. The seed is a visual prop, never an item in the world. */
public final class GrassMouseForage {
    private GrassMouseForage() {}
    public static final int DIP=8,GRIP=13,LIFT=16,SWALLOW=34,END=42;

    static boolean ready(int still,int left,int now,int next) {
        return still>=8&&left>=END&&now>=next;
    }

    static boolean grass(Level level,BlockPos pos) {
        if(!level.isLoaded(pos))return false;
        var state=level.getBlockState(pos);
        return state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS);
    }

    private static boolean soil(Level level,BlockPos pos) {
        var floor=level.getBlockState(pos.below());
        return floor.is(Blocks.GRASS_BLOCK)||floor.is(Blocks.DIRT)||floor.is(Blocks.COARSE_DIRT)
                ||floor.is(Blocks.PODZOL)||floor.is(Blocks.ROOTED_DIRT);
    }

    static boolean canGather(Level level,BlockPos cover,Vec3 feet) {
        if(Math.abs(feet.y()-cover.getY())>.02||!grass(level,cover)||!soil(level,cover))return false;
        var at=BlockPos.containing(feet);
        if(at.equals(cover))return true;
        // Cover can stop just short of a tuft. Check the soil and open space under the mouse too.
        return level.isLoaded(at)&&level.getBlockState(at).isAir()&&soil(level,at);
    }

    public static boolean holding(float age) {return age>=GRIP&&age<SWALLOW;}
}
