package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/** Local light at a grounded Cassiopea's frills. Keep the beat going in
 * dark water and ease the arms open again when the light returns. */
final class JellyfishRest {
    private boolean dim;
    private float previous,amount;

    void tick(LevelReader sea,Vec3 feet,int phase,boolean settled) {
        previous=amount;
        if(!settled)dim=false;
        else if(phase%10==0)dim=darkBed(sea,feet);
        float step=dim?1F/64:settled?-1F/32:-1F/8;
        amount=Math.clamp(amount+step,0,1);
    }

    private boolean darkBed(LevelReader sea,Vec3 feet) {
        // On mud the bell sits an eighth of a block below the water cell.
        var water=BlockPos.containing(feet.x,feet.y+.2,feet.z);
        if(!sea.hasChunkAt(water))return false;
        var bed=water.below();
        var floor=sea.getBlockState(bed);
        boolean mud=floor.is(Blocks.MUD);
        // Query the local shapes only, even at the edge of a loaded chunk.
        if(!mud&&!floor.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE,bed))return false;
        if(Math.abs(feet.y-(water.getY()-(mud?.125:0)))>.015)return false;
        var cell=sea.getBlockState(water);
        if(!cell.getFluidState().is(Fluids.WATER)||!cell.getCollisionShape(EmptyBlockGetter.INSTANCE,water).isEmpty())return false;
        // Include sky darkening and local lamps. A two-level gap keeps the
        // rosette from fluttering as the light crosses the threshold.
        return sea.getMaxLocalRawBrightness(water)<=(dim?5:3);
    }

    float pose(float partialTicks) {return Mth.lerp(partialTicks,previous,amount);}
    float rate(boolean drifting) {return drifting?1:1-.35F*amount;}
}
