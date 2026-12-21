package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SF2-28. Pause beside the foot of a tall kelp stem and sample the water with the rhinophores. */
final class SeaSlugHoldfast {
    static final int TICKS=28, BETWEEN_STARTS=8*Crawler.CHECK_EVERY;
    private static final TagKey<Block> GRAVELS=TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"gravels"));
    private int ready,end,side;
    private Vec3 anchor;
    private BlockPos stem;

    boolean active() {return anchor!=null;}
    void cancel() {anchor=null;stem=null;}

    // One signed start time. A client entering range halfway through sees just the remaining turn.
    long stamp(long now) {return active()?side*(now+1):0;}
    static float turn(long stamp,long now,float partial) {
        if(stamp==0) return 0;
        float age=now-(Math.abs(stamp)-1)+partial;
        float f=Math.clamp(Math.min(age/8F,(TICKS-age)/10F),0F,1F);
        return f==0?0:Math.copySign(f*f*(3-2*f),stamp);
    }

    void update(LevelReader sea,int age,boolean look,boolean calm,Vec3 feet,float yaw) {
        if(active()) {
            if(!calm||age>=end||!anchor.equals(feet)||!rooted(sea,BlockPos.containing(feet),stem)) cancel();
            return;
        }
        if(!look||!calm||age<ready) return;
        var here=BlockPos.containing(feet);
        if(feet.y!=here.getY()) return;
        // Only the nearest cardinal neighbour, never a diagonal. Keep the whole sweep on these two tiles.
        double x=feet.x-here.getX()-.5,z=feet.z-here.getZ()-.5;
        if(Math.max(Math.abs(x),Math.abs(z))<.1||Math.min(Math.abs(x),Math.abs(z))>=.25) return;
        int dx=Math.abs(x)>Math.abs(z)?(x>0?1:-1):0;
        int dz=dx==0?(z>0?1:-1):0;
        var near=here.offset(dx,0,dz);
        if(!rooted(sea,here,near)) return;
        // Crawler has already chosen its safe heading. Only investigate a stem alongside, never steer into it.
        var forward=Vec3.directionFromRotation(0,yaw);
        double lateral=dx*forward.z-dz*forward.x;
        if(Math.abs(lateral)<.4||dx*forward.x+dz*forward.z<-.25) return;
        side=lateral>0?1:-1;
        anchor=feet;
        stem=near;
        end=age+TICKS;
        ready=age+BETWEEN_STARTS;
    }

    private static boolean rooted(LevelReader sea,BlockPos here,BlockPos stem) {
        if(!sea.hasChunkAt(stem)||!sea.hasChunkAt(here)||!sea.getBlockState(stem).is(Blocks.KELP_PLANT)) return false;
        var top=sea.getBlockState(stem.above());
        if(!top.is(Blocks.KELP_PLANT)&&!top.is(Blocks.KELP)) return false;
        var water=sea.getBlockState(here);
        return water.is(Blocks.WATER)&&water.getFluidState().isSource()
                &&bed(sea.getBlockState(stem.below()))&&bed(sea.getBlockState(here.below()));
    }

    private static boolean bed(BlockState state) {
        return state.is(Blocks.SAND)||state.is(Blocks.GRAVEL)||state.is(Blocks.STONE)
                ||state.is(Blocks.CLAY)||state.is(Blocks.DIRT)||state.is(Blocks.ANDESITE)
                ||state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(BlockTags.SAND)||state.is(GRAVELS);
    }
}
