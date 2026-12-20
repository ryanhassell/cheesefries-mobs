package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverLee;
import org.realisticworldgen.planet.RiverLifeSpeeds;

import java.util.List;
import java.util.function.BiFunction;

/** RL-25. An otter can cut across a rock's slack water on its way up to a fish.
 *  One short leg at swimming speed, then the ordinary pursuit and take rules apply. */
final class OtterCurrent {
    private static final int SEARCH=20,LEG=8;
    private static final double ENTRY_SPEED=.14;
    private final BiFunction<LevelReader,BlockPos,Vec3> flow;
    private Vec3 aim,order;
    private int until;

    OtterCurrent(BiFunction<LevelReader,BlockPos,Vec3> flow) {this.flow=flow;}

    /** Same free stream and strength rule as SalmonRunGoal. Still ponds and missing flow data keep ordinary hunts. */
    boolean allows(LevelReader level,Vec3 fish,double strength) {
        var at=BlockPos.containing(fish);
        if(!level.hasChunkAt(at)) return false;
        Vec3 u=strength>0?flow.apply(level,at):null;
        if(u==null) return true;
        double v=u.horizontalDistance();
        if(v*strength<=RiverLifeSpeeds.OTTER_CHASE_MAX) return true;
        return sheltered(level,fish,u,v);
    }

    private static boolean sheltered(LevelReader level,Vec3 p,Vec3 u,double speed) {
        double dx=u.x/speed,dz=u.z/speed;
        var end=BlockPos.containing(p.x-dx*RiverLee.UPSTREAM,p.y,p.z-dz*RiverLee.UPSTREAM);
        return loaded(level,BlockPos.containing(p),end)&&RiverLee.factor(level,p.x,p.y,p.z,dx,dz)>0;
    }

    void steer(MoveControl<?> control,LevelReader level,AABB body,Vec3 fish,double strength,int chase,
               double speedSqr,double chaseSpeed) {
        var shelter=approach(level,body,fish,strength,chase,speedSqr);
        order=shelter!=null?shelter:fish.add(0,.2,0);
        control.setWantedPosition(order.x,order.y,order.z,shelter!=null?chaseSpeed*.55:chaseSpeed);
    }

    /** SwimControl retains a point after navigation stops. Leave a newer breath or escape order alone. */
    void cancel(MoveControl<?> control,Vec3 here) {
        if(order!=null&&control.hasWanted()&&control.getWantedX()==order.x&&control.getWantedY()==order.y
                &&control.getWantedZ()==order.z)
            control.setWantedPosition(here.x,here.y,here.z,0);
        order=null;
        aim=null;
    }

    /** Null means swim straight at the fish. A new search is possible just once a second of active pursuit. */
    Vec3 approach(LevelReader level,AABB body,Vec3 fish,double strength,int chase,double speedSqr) {
        // At sprint speed the otter could coast into the rock before completing the turn.
        if(speedSqr>ENTRY_SPEED*ENTRY_SPEED) {aim=null;return null;}
        if(chase>=until) aim=null;
        if(aim==null&&chase%SEARCH!=1) return null;
        aim=waypoint(level,body,fish,strength,chase);
        return aim;
    }

    private Vec3 waypoint(LevelReader level,AABB body,Vec3 fish,double strength,int chase) {
        var from=body.getBottomCenter();
        var at=BlockPos.containing(from);
        if(strength<=0||(aim==null&&from.distanceToSqr(fish)<=9)||!level.hasChunkAt(at)) return null;
        Vec3 u=flow.apply(level,at);
        if(u==null||u.horizontalDistance()*strength<=RiverLifeSpeeds.FISH_HARD
                ||fish.subtract(from).dot(u)>=0) return null;
        Vec3 point=aim;
        if(point==null) {
            int ux=Math.abs(u.x)>=Math.abs(u.z)?(u.x>0?-1:1):0,uz=ux==0?(u.z>0?-1:1):0;
            // Include the upstream neighbour of the furthest candidate, both sides of the channel.
            int d=RiverLee.UPSTREAM+1;
            if(!loaded(level,at.offset(2*uz,0,-2*ux),at.offset(ux*d-2*uz,0,uz*d+2*ux))) return null;
            long found=RiverLee.pocketNear(level,at,ux,uz,-uz,ux);
            if(found==Long.MIN_VALUE) return null;
            var cell=BlockPos.of(found);
            // Aim a little short of the rock to leave room to turn out of the eddy.
            point=new Vec3(cell.getX()+.5-.7*ux,from.y,cell.getZ()+.5-.7*uz);
            until=chase+LEG;
        }
        var leg=point.subtract(from);
        var exit=fish.subtract(point);
        if(leg.lengthSqr()>16||leg.lengthSqr()<.7*.7||exit.lengthSqr()>=from.distanceToSqr(fish)||leg.dot(u)>=0)
            return null;
        if(!sheltered(level,point,u,u.horizontalDistance())) return null;
        if(!clear(level,body,leg)||!clear(level,body.move(leg),exit.lengthSqr()>9?exit.normalize().scale(3):exit))
            return null;
        return point;
    }

    /** Conservative sweep of the real swimming body, including the turn back towards the fish. */
    private static boolean clear(LevelReader level,AABB body,Vec3 travel) {
        var bounds=body.expandTowards(travel);
        var lo=BlockPos.containing(bounds.minX,bounds.minY,bounds.minZ);
        var hi=BlockPos.containing(bounds.maxX,bounds.maxY,bounds.maxZ);
        if(!level.hasChunksAt(lo,hi)) return false;
        for(var p:BlockPos.betweenClosed(lo,hi))
            if(!level.getBlockState(p).is(Blocks.WATER)&&body.collidedAlongVector(travel,List.of(new AABB(p)))) return false;
        return true;
    }

    private static boolean loaded(LevelReader level,BlockPos a,BlockPos b) {
        return level.hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b));
    }
}
