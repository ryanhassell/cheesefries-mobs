package org.realisticworldgen.fabric;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** RL-19b. The resident takes a loose twig on its outing. Only look at the
 * colony's own moorings, never take a construction log or spend winter stock. */
record BeaverPeek(BlockPos at,Spot spot) {
    enum Spot {RAFT,WATER}

    static Spot probe(LevelReader level,BlockPos pos) {
        return level.hasChunkAt(pos)?spot(level,pos):null;
    }

    private static Spot spot(LevelReader level,BlockPos pos) {
        var state=level.getBlockState(pos);
        boolean raft=state.getBlock() instanceof BranchRaftBlock;
        if(raft ? !state.getValue(BranchRaftBlock.WATERLOGGED) : !state.is(Blocks.WATER))return null;
        if(!level.getBlockState(pos.above()).isAir())return null;
        return raft?Spot.RAFT:Spot.WATER;
    }

    /** Same four pond moorings or single upstream mooring as BeaverWorks.raftSite.
     * An open patch of water must not hide a stocked raft on the far side. */
    static BeaverPeek choose(BlockPos center,Direction upstream,BlockPos dam,Function<BlockPos,Spot> read) {
        BlockPos water=null;
        for(var way:Direction.Plane.HORIZONTAL) {
            if(upstream!=null&&way!=upstream)continue;
            var at=center.relative(way,upstream==null?2:3);
            var found=read.apply(at);
            if(found==Spot.RAFT)return new BeaverPeek(at,found);
            if(found==Spot.WATER&&water==null)water=at;
        }
        if(dam!=null&&center.closerThan(dam,24)) {
            var found=read.apply(dam);
            if(found!=null)return new BeaverPeek(dam,found);
        }
        return water==null?null:new BeaverPeek(water,Spot.WATER);
    }

    boolean close(Vec3 feet) {
        double dx=feet.x-at.getX()-.5,dz=feet.z-at.getZ()-.5;
        return dx*dx+dz*dz<2.25&&Math.abs(feet.y-at.getY())<1.25;
    }

    // A short ray on arrival and every five chewing ticks. No sight work when
    // the resident has drifted away, dived or is still swimming to the site.
    boolean canNibble(LevelReader level,Vec3 feet,Vec3 eye,boolean submerged,int elapsed) {
        if(submerged||!close(feet))return false;
        if(elapsed%5!=0)return true;
        return visible(level,eye);
    }

    boolean visible(LevelReader level,Vec3 eye) {
        if(!ready(level,BlockPos.containing(eye)))return false;
        var target=new Vec3(at.getX()+.5,at.getY()+.8,at.getZ()+.5);
        return level.clip(new ClipContext(eye,target,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,
                CollisionContext.empty())).getType()==HitResult.Type.MISS;
    }

    boolean ready(LevelReader level,BlockPos from) {
        return level.hasChunksAt(BlockPos.min(from,at),BlockPos.max(from,at))&&spot(level,at)==spot;
    }
}
