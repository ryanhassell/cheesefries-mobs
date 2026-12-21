package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Wildlife-50 #22. Prefer a bank the animal can actually reach before its sprint runs out.
 * Only the five existing outward headings are considered. No pathfinding or terrain model. */
record BasiliskRun(Vec3 way,int surface,BlockPos landing) {
    static final double SPEED=.394;
    static final int TICKS=38;
    private static final float[] ANGLES={0,.49F,-.49F,1.05F,-1.05F};

    static BasiliskRun find(LevelReader level,Vec3 feet,Vec3 danger) {
        Vec3 away=feet.subtract(danger).multiply(1,0,1).normalize();
        if(away.lengthSqr()<.5)away=new Vec3(0,0,1);
        int top=(int)Math.round(feet.y);
        if(Math.abs(feet.y-top)>.15)return null;
        BasiliskRun open=null;
        for(float angle:ANGLES) {
            var run=trace(level,feet,away.yRot(angle),top);
            if(run==null)continue;
            if(run.landing!=null)return run;
            if(open==null)open=run;
        }
        return open;
    }

    private static BasiliskRun trace(LevelReader level,Vec3 feet,Vec3 way,int top) {
        int wetAt=0;
        BlockPos last=null;
        var step=way.scale(SPEED);
        for(int i=1;i<=TICKS;i++) {
            if(wetAt==0&&i>11)return null;
            var at=feet.add(step.scale(i));
            var below=BlockPos.containing(at.x,top-1,at.z);
            if(below.equals(last))continue;
            if(wetAt==0) {
                if(bank(level,below)) {last=below;continue;}
                if(!water(level,below)) {
                    below=below.below();
                    if(!water(level,below))return null;
                    top--;
                }
                wetAt=i;
            } else if(!water(level,below)) {
                // Leave two strides for the jump. Reject a lone rock or a low overhang.
                if((i-wetAt)*SPEED<2||i>TICKS-2||!bank(level,below)
                        ||!bank(level,BlockPos.containing(at.x+way.x*.75,top-1,at.z+way.z*.75))
                        ||!bank(level,BlockPos.containing(at.x+way.x*1.5,top-1,at.z+way.z*1.5)))return null;
                return new BasiliskRun(way,top,below);
            }
            last=below;
        }
        // On a broad river allow the full open-water sprint, then return control to FloatGoal.
        return wetAt>0?new BasiliskRun(way,top,null):null;
    }

    private static boolean water(LevelReader sea,BlockPos p) {
        if(!sea.hasChunkAt(p))return false;
        var block=sea.getBlockState(p);
        return block.getFluidState().is(Fluids.WATER)&&!block.is(Blocks.BUBBLE_COLUMN)
                &&block.getCollisionShape(sea,p).isEmpty()&&sea.getBlockState(p.above()).isAir();
    }

    private static boolean bank(LevelReader sea,BlockPos p) {
        if(!sea.hasChunkAt(p))return false;
        var floor=sea.getBlockState(p);
        if(!floor.getFluidState().isEmpty()||floor.is(Blocks.MAGMA_BLOCK)||floor.is(Blocks.CACTUS)
                ||!floor.isFaceSturdy(sea,p,Direction.UP))return false;
        var foot=sea.getBlockState(p.above());
        return (foot.isAir()||foot.is(Blocks.SHORT_GRASS)||foot.is(Blocks.FERN))
                &&sea.getBlockState(p.above(2)).isAir();
    }

    boolean wet(LevelReader sea,Vec3 feet) {
        return water(sea,BlockPos.containing(feet.x,surface-1,feet.z));
    }

    boolean pushOff(Vec3 feet) {
        // Use the same stride grid as trace(), including when crossing a diagonal corner.
        return landing!=null&&landing.equals(BlockPos.containing(feet.x+way.x*2*SPEED,surface-1,feet.z+way.z*2*SPEED));
    }

    boolean clear(LevelReader sea,Vec3 feet,AABB body,boolean entered,boolean jumping) {
        if(feet.y<surface-.32||feet.y>surface+1.5)return false;
        if(landing!=null&&!bank(sea,landing))return false;
        var swept=body.expandTowards(way.scale(SPEED));
        var lo=BlockPos.containing(swept.minX,surface-1,swept.minZ);
        var hi=BlockPos.containing(swept.maxX,surface-1,swept.maxZ);
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            if(water(sea,p))continue;
            if(bank(sea,p)) {
                if(!entered||jumping||landing!=null&&landing.distManhattan(p)<=1)continue;
                return false;
            }
            // The takeoff bank can be one block higher than the water.
            if(entered||jumping||!bank(sea,p.above()))return false;
        }
        return true;
    }
}
