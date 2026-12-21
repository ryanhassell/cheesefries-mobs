package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/** A short, local retreat as a boat crosses a shallow patch. Each eel
 * reacts to its own view of the hull, so the retreat follows its track. */
final class GardenEelWake {
    private long until=Long.MIN_VALUE;

    void reset() {until=Long.MIN_VALUE;}
    boolean retreat(long now,long diverStart) {return now>=diverStart||now<until;}

    void pass(LevelReader sea,BlockPos hole,Vec3 hull,Vec3 movement,long now) {
        // Let the existing forty-tick emergence finish between wakes.
        if(now<until+40)return;
        double dx=hole.getX()+.5-hull.x,dz=hole.getZ()+.5-hull.z;
        double speed2=movement.horizontalDistanceSqr();
        if(dx*dx+dz*dz>2.5*2.5||speed2<.08*.08)return;
        double across=dx*movement.z-dz*movement.x;
        double ahead=dx*movement.x+dz*movement.z;
        if(across*across>1.1*1.1*speed2||ahead<-.6*Math.sqrt(speed2))return;

        // A floating hull straddles the surface. Sample just under it
        // and require an uninterrupted water path from the burrow.
        var keel=hull.add(0,-.32,0);
        var wet=BlockPos.containing(keel);
        int depth=wet.getY()-hole.getY()+1;
        if(depth<2||depth>8||!sea.hasChunkAt(wet)
                ||!sea.getBlockState(wet.above()).isAir())return;
        var water=sea.getBlockState(wet).getFluidState();
        if(!water.is(Fluids.WATER)||hull.y>wet.getY()+water.getOwnHeight()+.02)return;
        boolean clear=BlockGetter.traverseBlocks(Vec3.atCenterOf(hole),keel,sea,(level,p)->{
            if(!level.hasChunkAt(p))return Boolean.FALSE;
            var state=level.getBlockState(p);
            return state.is(Blocks.WATER)&&state.getFluidState().is(Fluids.WATER)?null:Boolean.FALSE;
        },level->true);
        if(clear)until=now+32;
    }
}
