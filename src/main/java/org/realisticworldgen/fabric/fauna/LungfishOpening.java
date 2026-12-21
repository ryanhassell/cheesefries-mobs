package org.realisticworldgen.fabric.fauna;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A short, level lane under a lily pad to a breathing space beside it.
 * Check the second open column as well: the snout reaches past the hitbox. */
record LungfishOpening(BlockPos pad,Direction heading) {
    static final int LIMIT=60;

    static boolean loaded(LevelReader sea,BlockPos cell) {
        // Vanilla flow samples the four neighbours of each still-water check.
        return sea.hasChunksAt(cell.getX()-1,cell.getZ()-1,cell.getX()+1,cell.getZ()+1);
    }

    static LungfishOpening find(LevelReader sea,BlockPos pad,Vec3 at,float yaw,Predicate<BlockPos> still) {
        if(!loaded(sea,pad)||!sea.getBlockState(pad.above()).is(Blocks.LILY_PAD))return null;
        var ahead=Direction.fromYRot(yaw);
        for(var dir:new Direction[]{ahead,ahead.getClockWise(),ahead.getCounterClockWise(),ahead.getOpposite()}) {
            var lane=new LungfishOpening(pad,dir);
            if(lane.contains(at)&&lane.open(sea)&&still.test(lane.gap())) {
                // The tail sweeps outside the collision box while turning. Check this once per attempt.
                for(var p:BlockPos.betweenClosed(pad.offset(-1,-1,-1),pad.offset(1,0,1)))
                    if(!source(sea,p))return null;
                return lane;
            }
        }
        return null;
    }

    BlockPos gap() {return pad.relative(heading);}

    boolean contains(Vec3 at) {
        double dx=at.x-pad.getX()-.5,dz=at.z-pad.getZ()-.5;
        double along=dx*heading.getStepX()+dz*heading.getStepZ();
        double across=dx*heading.getStepZ()-dz*heading.getStepX();
        // Keep the .69-wide fish within the two checked columns, even if pushed.
        return Math.abs(across)<=.15&&along>=-.15&&along<=1.15&&at.y>=pad.getY()-1&&at.y<=pad.getY()+.55;
    }

    private static boolean source(LevelReader sea,BlockPos cell) {
        var state=sea.getBlockState(cell);
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }

    boolean open(LevelReader sea) {
        var to=gap();
        var nose=to.relative(heading);
        if(!loaded(sea,to))return false;
        return sea.getBlockState(pad.above()).is(Blocks.LILY_PAD)
                &&source(sea,pad)&&source(sea,pad.below())
                &&source(sea,to)&&source(sea,to.below())&&sea.getBlockState(to.above()).isAir()
                &&source(sea,nose)&&source(sea,nose.below())&&sea.getBlockState(nose.above()).isAir();
    }

    Vec3 alignment(Vec3 at) {
        var delta=Vec3.atBottomCenterOf(gap()).add(0,-.4,0).subtract(at);
        // Get the back well below the pad before swimming out.
        return Math.abs(delta.y)>.08?new Vec3(0,delta.y,0):delta;
    }
}
