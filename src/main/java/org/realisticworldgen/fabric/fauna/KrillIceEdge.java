package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** SF2-22 cosmetic grazing. Pause at a gap in the ice, then sink back into the orbit.
 * Server motion only. The existing night layer lights the animals throughout the pass. */
final class KrillIceEdge {
    private static final double TOP=.8, SPEED=KrillSwarm.RISE;
    private static final int HOLD=60;
    private BlockPos ice;
    private double startY;
    private int ready,until,feeding;

    boolean due(int tick,int id) {
        return ice!=null||tick>=ready&&Math.floorMod(tick+id,SwarmEntity.THINK_EVERY)==0;
    }

    static boolean mayGraze(boolean free,int scatter,boolean named,boolean persistent) {
        return free&&scatter==0&&!named&&!persistent;
    }

    void stop() {
        ice=null;
    }

    Vec3 step(LevelReader sea,int tick,Vec3 feet,double surface,Vec3 cruise,boolean allowed) {
        if(!allowed) {
            stop();
            return cruise;
        }
        double centre=feet.y+KrillSwarm.HEIGHT/2;
        if(ice==null) {
            // The column look reports the top water cell's fluid height just below the floe.
            var roof=BlockPos.containing(feet.x,surface+.5,feet.z);
            double depth=roof.getY()-centre;
            if(tick<ready||depth<1.5||depth>4.2||!edge(sea,roof))return cruise;
            ice=roof;
            startY=centre;
            feeding=0;
            until=tick+420;
            ready=tick+1200;
        } else if(tick>=until||!ice.equals(BlockPos.containing(feet.x,ice.getY(),feet.z))
                ||centre<startY-.05||centre>ice.getY()-KrillSwarm.MIN_CENTRE_DEPTH||!edge(sea,ice)) {
            stop();
            return cruise;
        }

        double target=ice.getY()-TOP;
        if(feeding>=HOLD) {
            target=startY;
            if(centre<=startY+SPEED) {
                stop();
                return cruise;
            }
        } else if(feeding>0||centre>=target-SPEED) {
            // A single shallow dip under the lip. Start and finish level.
            target-=.12*(1-Math.cos(2*Math.PI*feeding++/HOLD));
        }
        if(!clear(sea,feet)) {
            stop();
            return cruise;
        }
        return new Vec3(0,Math.clamp(target-centre,-SPEED,SPEED),0);
    }

    private static boolean edge(LevelReader sea,BlockPos roof) {
        if(!sea.hasChunkAt(roof)||!sea.getBlockState(roof).is(Blocks.ICE))return false;
        for(var dir:Direction.Plane.HORIZONTAL) {
            var p=roof.relative(dir);
            if(sea.hasChunkAt(p)&&water(sea,p)&&sea.getBlockState(p.above()).isAir())return true;
        }
        return false;
    }

    // The cloud stays above its original footprint. Check the whole return route, including its sides.
    private boolean clear(LevelReader sea,Vec3 feet) {
        double r=KrillSwarm.WIDTH/2;
        double lowY=Math.min(feet.y,startY-KrillSwarm.HEIGHT/2);
        var low=BlockPos.containing(feet.x-r,lowY,feet.z-r);
        var high=BlockPos.containing(feet.x+r,ice.getY()-1,feet.z+r);
        if(!sea.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high))if(!water(sea,p))return false;
        return true;
    }

    private static boolean water(LevelReader sea,BlockPos p) {
        var state=sea.getBlockState(p);
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }
}
