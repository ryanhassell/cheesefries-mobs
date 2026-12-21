package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Reach a loose shell or plant on the same shelf before working on it. */
abstract class ReefForager extends ReefAnimal {
    private BlockPos target;
    private int next,timeout;
    ReefForager(EntityType<? extends ReefForager> type,Level level) {super(type,level);}
    abstract boolean accepts(BlockState state);
    abstract int contact();
    abstract int duration();
    abstract boolean harvest(ServerLevel level,BlockPos pos,BlockState state);
    private void stop(int pause) {
        target=null;
        next=tickCount+pause;
        frame(0);
    }
    boolean canGather(ServerLevel level) {return ArcherfishTargets.griefing(level);}
    boolean ready(ServerLevel level,BlockPos p,BlockState state,boolean choosing) {return true;}
    private boolean valid(ServerLevel level,BlockPos p,boolean choosing) {
        if(!level.hasChunkAt(p))return false;
        var state=level.getBlockState(p);
        if(state.is(net.minecraft.world.level.block.Blocks.KELP)&&!level.getBlockState(p.below()).is(net.minecraft.world.level.block.Blocks.KELP_PLANT))return false;
        return state.getFluidState().is(net.minecraft.tags.FluidTags.WATER)&&accepts(state)&&ready(level,p,state,choosing);
    }
    @Override final boolean encounter(ServerLevel level) {
        if(action()>=contact()) {
            if(action()>=duration())stop(470+random.nextInt(230));
            else frame(action()+1);
            return true;
        }
        if(!canGather(level)) {
            if(target!=null)stop(0);
            return false;
        }
        if(target==null&&tickCount>=next) {
            next=tickCount+64;
            for(var cell:BlockPos.withinManhattan(blockPosition(),4)) {
                if(cell.getY()!=getBlockY()||!valid(level,cell,true))continue;
                target=cell.immutable();
                timeout=tickCount+128;
                break;
            }
        }
        if(target==null)return false;
        if(!valid(level,target,false)||target.getY()!=getBlockY()||tickCount>timeout) {
            stop(32);
            return false;
        }
        var center=Vec3.atBottomCenterOf(target);
        var to=center.subtract(position()).multiply(1,0,1);
        if(to.lengthSqr()>.61) {
            frame(0);
            walk(to.normalize());
            return true;
        }
        if(to.lengthSqr()>.01)face(center);
        frame(action()+1);
        if(action()==contact()&&!harvest(level,target,level.getBlockState(target)))stop(25);
        return true;
    }
}
