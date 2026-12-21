package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

/** BF-B10. The claws find purchase on the bottom, well inside the general dive arrival radius. */
final class IguanaForage {
    private IguanaForage() {}

    static boolean rooted(LevelReader level,BlockPos floor) {
        if(!level.hasChunkAt(floor)) return false;
        var weed=level.getBlockState(floor.above());
        return MarineIguana.algae(weed)&&level.getBlockState(floor).isFaceSturdy(level,floor,Direction.UP);
    }

    static boolean keep(LevelReader level,BlockPos floor,Spots.Claims claims,UUID who,long now) {
        return rooted(level,floor)&&claims.refresh(floor,MarineIguana.FLOOR_CLAIM,who,now);
    }

    static boolean planted(BlockPos floor,Vec3 feet,Vec3 velocity) {
        if(floor==null||velocity.lengthSqr()>.05*.05) return false;
        double height=feet.y-(floor.getY()+1);
        return height>=0&&height<=.03&&Math.abs(feet.x-floor.getX()-.5)<=.27&&Math.abs(feet.z-floor.getZ()-.5)<=.27;
    }

    /** Inside this one cell, brake the dive and ease down onto the rock. Leave room on either side
     *  for the second grazer. Release to ordinary swimming on displacement or a knockback. */
    static Vec3 grip(BlockPos floor,Vec3 feet,Vec3 velocity) {
        if(floor==null||velocity.lengthSqr()>.25*.25) return null;
        double x=feet.x-floor.getX()-.5,z=feet.z-floor.getZ()-.5,h=feet.y-(floor.getY()+1);
        if(Math.abs(x)>.47||Math.abs(z)>.47||h<0||h>.55) return null;
        double vx=velocity.x*.42+pull(x);
        double vz=velocity.z*.42+pull(z);
        double vy=Math.max(-h,Math.clamp(velocity.y*.42-h*.18,-.06,.06));
        return new Vec3(vx,vy,vz);
    }

    private static double pull(double offset) {
        double target=Math.clamp(offset,-.23,.23);
        return Math.clamp((target-offset)*.2,-.024,.024);
    }
}
