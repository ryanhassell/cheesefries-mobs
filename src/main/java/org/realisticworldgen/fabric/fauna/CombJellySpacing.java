package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Give a nearby comb jelly a little room without leaving the group.
 * The route ends half a block short and the jelly coasts. */
final class CombJellySpacing {
    private CombJellySpacing() {}

    static boolean ready(double y,double surface,double bed,int flash,int rest) {
        return CombJellyRules.mayFlash(flash,rest)&&Double.isFinite(surface)&&Double.isFinite(bed)
                &&CombJellyRules.inBand(y,surface,bed);
    }

    static Vec3 apart(Vec3 here,Vec3 other,int id,int otherId) {
        if(here.distanceToSqr(other)>.9*.9||Math.abs(here.y-other.y)>.55)return null;
        var away=here.subtract(other).multiply(1,0,1);
        // Vertically aligned animals still choose opposite sides.
        if(away.lengthSqr()<1e-6)away=new Vec3(id<otherId?1:-1,0,0);
        return here.add(away.normalize().scale(1.05));
    }

    static boolean keep(LevelReader sea,Vec3 here,Vec3 other,Vec3 to,int age) {
        if(age>=40||here.distanceToSqr(other)>1.5*1.5)return false;
        return (to.x-here.x)*(here.x-other.x)+(to.z-here.z)*(here.z-other.z)>=0
                &&(age%4!=0||clear(sea,here,to));
    }

    static double speed(Vec3 here,Vec3 to,float yaw) {
        // SwimControl turns even at zero thrust. Don't row into a neighbour
        // while coming around to face away from it.
        float bearing=(float)(Mth.atan2(to.z-here.z,to.x-here.x)*Mth.RAD_TO_DEG)-90;
        return Math.abs(Mth.wrapDegrees(bearing-yaw))<=25?1:0;
    }

    static boolean crowded(Vec3 here,Vec3 to,Vec3 third) {
        var step=to.subtract(here);
        double along=Math.clamp(third.subtract(here).dot(step)/step.lengthSqr(),0,1);
        return here.add(step.scale(along)).distanceToSqr(third)<.7*.7;
    }

    static boolean clear(LevelReader sea,Vec3 here,Vec3 to) {
        if(!(here.distanceToSqr(to)<=1.4*1.4))return false;
        // Reserve the lobes, room to coast, and a full block beneath
        // and above the jelly throughout this short, level movement.
        var box=new AABB(here,to).inflate(.46,0,.46).expandTowards(0,CombJellyRules.HEIGHT+.10,0)
                .inflate(0,1,0);
        var low=BlockPos.containing(box.minX,box.minY,box.minZ);
        var high=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        if(!sea.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=sea.getBlockState(p);
            if(!state.getFluidState().is(Fluids.WATER)||!state.getCollisionShape(EmptyBlockGetter.INSTANCE,p).isEmpty())
                return false;
        }
        return true;
    }
}
