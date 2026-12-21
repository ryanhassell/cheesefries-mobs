package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Match the sprig already worn to a living stand alongside the crab.
 * The foraging action and all plant cutting remain in ReefForager. */
final class DecoratorSway {
    static final byte START=103,STOP=104;
    static final int DURATION=36;
    private static final int SETTLE=8,RECHECK=40,COOLDOWN=180;
    private long last,next,start;
    private int still,worn;
    private BlockPos plant;
    private Vec3 origin;

    boolean active() {return plant!=null;}

    byte step(LevelReader sea,long now,Vec3 feet,int cover,boolean idle) {
        boolean continuous=now-last==1;
        last=now;
        if(active()) {
            if(!continuous||!idle||cover!=worn||origin.distanceToSqr(feet)>.015*.015
                    ||!clear(sea,feet,cover)||!match(sea,plant,cover)) {
                plant=null;
                return STOP;
            }
            if(now-start>=DURATION)plant=null;
            return 0;
        }
        if(!idle||cover==DecoratorCrab.BARE||now<next) {still=0;return 0;}
        if(!continuous||cover!=worn)still=0;
        worn=cover;
        if(++still<SETTLE)return 0;
        still=0;
        next=now+RECHECK;
        if(!clear(sea,feet,cover))return 0;
        var here=BlockPos.containing(feet);
        for(var dir:Direction.Plane.HORIZONTAL) {
            var p=here.relative(dir);
            if(!match(sea,p,cover))continue;
            plant=p;
            origin=feet;
            start=now;
            next=now+COOLDOWN;
            return START;
        }
        return 0;
    }

    private static boolean same(BlockState state,int cover) {
        return cover==DecoratorCrab.GRASS&&(state.is(Blocks.SEAGRASS)||state.is(Blocks.TALL_SEAGRASS))
                ||cover==DecoratorCrab.KELP&&(state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT));
    }

    private static boolean match(LevelReader sea,BlockPos p,int cover) {
        if(!sea.hasChunkAt(p))return false;
        var plant=sea.getBlockState(p);
        if(!same(plant,cover))return false;
        var below=p.below();
        var root=sea.getBlockState(below);
        if(plant.is(Blocks.KELP_PLANT)&&!same(sea.getBlockState(p.above()),cover))return false;
        if(cover==DecoratorCrab.KELP&&root.is(Blocks.KELP_PLANT))return true;
        if(plant.is(Blocks.TALL_SEAGRASS)&&!sea.getBlockState(p.above()).is(Blocks.TALL_SEAGRASS))return false;
        return root.isFaceSturdy(sea,below,Direction.UP);
    }

    private static boolean clear(LevelReader sea,Vec3 feet,int cover) {
        var low=BlockPos.containing(feet.add(-.32,0,-.32));
        var high=BlockPos.containing(feet.add(.32,0,.32));
        if(feet.y-low.getY()>.005)return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            if(!sea.hasChunkAt(p))return false;
            var state=sea.getBlockState(p);
            if(!same(state,cover)&&!(state.is(Blocks.WATER)&&state.getFluidState().isSource()))return false;
            var floor=p.below();
            if(!sea.getBlockState(floor).isFaceSturdy(sea,floor,Direction.UP))return false;
        }
        return true;
    }
}
