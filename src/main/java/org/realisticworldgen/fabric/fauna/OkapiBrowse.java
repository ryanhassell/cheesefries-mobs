package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.Vec3;

/** The lower surface of the leaf that the raised muzzle can actually reach. */
record OkapiBrowse(Vec3 feet,float yaw,float scale,Vec3 contact,BlockPos leaf) {
    static final int TOUCH=29,DURATION=64;
    // Measured on the settled rig at full extension, in sixteenths of a block.
    static OkapiBrowse at(Vec3 feet,float yaw,float scale) {
        var tip=feet.add(new Vec3(0,2,23.45/16).scale(scale).yRot((float)-Math.toRadians(yaw)));
        return new OkapiBrowse(feet,yaw,scale,tip,BlockPos.containing(tip.add(0,.05,0)));
    }

    boolean aligned(Vec3 now,float size) {
        return size==scale&&now.distanceToSqr(feet)<=.0025
                &&Math.abs(contact.y-leaf.getY())<=.05;
    }

    boolean accessible(Level level) {
        if(!level.hasChunkAt(leaf))return false;
        var state=level.getBlockState(leaf);
        if(!(state.getBlock() instanceof LeavesBlock||state.is(BlockTags.LEAVES))||!state.getFluidState().isEmpty())
            return false;
        // Check the short path swept by the muzzle, including the space just below the leaf.
        var from=feet.add(0,1.75*scale,0);
        var to=contact.add(0,-.25*scale,0);
        var start=BlockPos.containing(from);
        var end=BlockPos.containing(to);
        for(var cell:BlockPos.betweenClosed(start,end)) {
            if(!level.hasChunkAt(cell))return false;
            var block=level.getBlockState(cell);
            if(!block.getFluidState().isEmpty()||!block.getCollisionShape(level,cell).isEmpty())return false;
        }
        return true;
    }
}
