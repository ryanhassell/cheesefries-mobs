package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** MF-B14. A loose gathering cell is a place to approach from. The eight-unit
 * hagfish still needs the food under its four-unit snout to work its tooth plate. */
record HagfishGrip(float yaw,Vec3 motion,boolean touching) {
    static final double SNOUT=.25,REACH=.125,SPEED=.075;

    static HagfishGrip step(LevelReader level,AABB body,float yaw,Vec3 food) {
        if(body.getXsize()>.31||body.getZsize()>.31||body.getYsize()>.21)return null;
        var feet=body.getCenter().with(Direction.Axis.Y,body.minY);
        var delta=food.subtract(feet);
        double d=delta.horizontalDistance();
        if(delta.lengthSqr()>36)return null;
        float toward=d<.015?yaw:(float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90;
        float turn=Mth.approachDegrees(yaw,toward,30);
        var forward=Vec3.directionFromRotation(0,turn);
        var error=delta.subtract(forward.scale(SNOUT));
        boolean touching=error.lengthSqr()<=REACH*REACH;
        // Dropped food floats. Put the snout just under a surface stack so the
        // top of the fish stays wet. Still measure contact to the real item.
        double ceiling=Math.floor(food.y)+1-body.getYsize()-.005;
        var aim=error;
        if(food.y>ceiling) {
            var above=BlockPos.containing(food).above();
            if(!level.hasChunkAt(above))return null;
            if(level.getBlockState(above).isAir())aim=error.with(Direction.Axis.Y,ceiling-feet.y);
        }
        var move=Math.abs(Mth.wrapDegrees(turn-toward))>30?Vec3.ZERO:
                aim.scale(Math.min(.35,SPEED/Math.max(.001,aim.length())));
        // GatherGoal runs every other tick. Include both moves and, during a
        // grip, the gap from the mouth to the food. Never read through a wall.
        var box=body.expandTowards(move.scale(2));
        if(touching)box=box.minmax(new AABB(feet,food));
        for(var p:BlockPos.betweenClosed(Mth.floor(box.minX),Mth.floor(box.minY),Mth.floor(box.minZ),
                Mth.floor(box.maxX),Mth.floor(box.maxY),Mth.floor(box.maxZ))) {
            if(!level.hasChunkAt(p)||!level.getBlockState(p).is(Blocks.WATER))return null;
        }
        return new HagfishGrip(turn,move,touching);
    }
}
