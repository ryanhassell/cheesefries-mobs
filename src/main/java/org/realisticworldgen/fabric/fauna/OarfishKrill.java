package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A hanging oarfish rises into a passing layer of krill. Only the
 * oarfish moves. The cloud remains available to the food web. */
final class OarfishKrill {
    // Measured from the foot of the hitbox to the upright rig's snout.
    static final double MOUTH=3.0;
    private int target=-1,ready,previous,age,contact;
    record Move(float heading,double speed,double rise) {}

    // A nearby diver, injury or the end of a hang all lower the display.
    boolean upright(int tick,int display,boolean free) {
        if(display==100&&free)return true;
        stop(tick);
        return false;
    }

    static boolean calm(int count,float flee) {return count>0&&flee==0;}

    boolean search(int tick,int id) {
        return target==-1&&tick>=ready&&(tick+id)%32==0;
    }

    int target() {return target;}

    void begin(int tick,int id) {
        previous=tick-1;
        age=contact=0;
        target=id;
    }

    void stop(int tick) {
        if(target==-1)return;
        target=-1;
        ready=tick+180;
    }

    static double distance(Vec3 feet,Vec3 centre) {
        var delta=centre.subtract(feet).add(0,-MOUTH,0);
        if(delta.y<.35||delta.y>2.3||delta.horizontalDistanceSqr()>2.6*2.6)
            return Double.POSITIVE_INFINITY;
        return delta.lengthSqr();
    }

    Move step(LevelReader level,int tick,Vec3 feet,Vec3 motion,float yaw,Vec3 centre) {
        if(target==-1)return null;
        var mouth=feet.add(0,MOUTH,0);
        var delta=centre.subtract(mouth);
        double radius=delta.horizontalDistance();
        if(tick-previous!=1||++age>80||radius>3.2||delta.y<-.55||delta.y>2.7
                ||motion.lengthSqr()>.14*.14||!clear(level,feet,mouth,centre)) {
            stop(tick);
            return null;
        }
        previous=tick;
        contact=radius<.55&&Math.abs(delta.y)<.25?contact+1:0;
        if(contact>=12) {
            stop(tick);
            return null;
        }
        // Turn before advancing. Leave the snout just inside the swarm
        // and follow its gentle drift without spinning around its centre.
        float heading=radius>.35?PelagicFish.bearing(delta):yaw;
        double speed=Math.abs(Mth.wrapDegrees(heading-yaw))>32?0:Math.clamp((radius-.21)*.18,0,.075);
        double rise=Math.clamp(delta.y*.16,-.032,radius>1.3?.019:.074);
        return new Move(heading,speed,rise);
    }

    private static boolean clear(LevelReader level,Vec3 feet,Vec3 mouth,Vec3 centre) {
        // Full upright ribbon including the trailing oars and plume,
        // plus clearance for the next swim step in any heading.
        var low=BlockPos.containing(feet.add(-1.5,-2.45,-1.5));
        var high=BlockPos.containing(feet.add(1.5,3.45,1.5));
        if(!level.hasChunksAt(low,high))return false;
        for(var cell:BlockPos.betweenClosed(low,high))
            if(!level.getBlockState(cell).is(Blocks.WATER))return false;
        return BlockGetter.traverseBlocks(mouth,centre,level,(sea,p)->
                sea.hasChunkAt(p)&&sea.getBlockState(p).is(Blocks.WATER)?null:Boolean.FALSE,sea->true);
    }
}
