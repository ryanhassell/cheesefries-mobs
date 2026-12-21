package org.realisticworldgen.fabric.mob;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static org.realisticworldgen.fabric.mob.PatrolWaterGoal.*;

/** MF-B12. A near-side approach followed by a short arc, never two unrelated
 *  samples on opposite sides of the diver. The centre stays where the pass began. */
public record SwimmerArc(Vec3 center,int turn,Supplier<Vec3> swimmer) {
    public static final int APPROACH_ALLOWANCE=60;
    public interface Observer {
        SwimmerArc observe(double reach);
    }

    /** A departing diver ends the pass. Also check the actual remaining chord,
     *  since arrival at the first point can be up to ARRIVED blocks early. */
    boolean safe(Vec3 from,Vec3 to,double limit) {
        var at=swimmer.get();
        return at!=null&&at.distanceToSqr(center)<=1.25*1.25&&clearOf(from,to,at,limit+.5);
    }

    private static boolean clearOf(Vec3 from,Vec3 to,Vec3 at,double distance) {
        double dx=to.x-from.x,dz=to.z-from.z;
        double x=at.x-from.x,z=at.z-from.z;
        double t=Math.clamp((x*dx+z*dz)/Math.max(1E-8,dx*dx+dz*dz),0,1);
        return (x-t*dx)*(x-t*dx)+(z-t*dz)*(z-t*dz)>=distance*distance;
    }

    boolean plan(World w,Patrol p,UUID who,BlockPos home,RandomSource random,List<BlockPos> cells,List<Vec3> points) {
        Vec3 start=w.position();
        double d=start.subtract(center).horizontalDistance();
        if(d<p.ringMin()+.75||start.distanceToSqr(center)>p.curiousReach()*p.curiousReach()
                ||Math.abs(start.y-center.y)>3) return false;
        double radius=p.ringMax()-(p.ringMax()-p.ringMin())*(.15+.2*random.nextDouble());
        double tangent=Math.acos(Math.min(1,radius/d));
        double bearing=Math.atan2(start.z-center.z,start.x-center.x)+turn*Math.max(.5,tangent);
        Vec3 first=point(start.y,radius,bearing),second=point(start.y,radius,bearing+turn*.95);
        var a=BlockPos.containing(first.x,home.getY(),first.z);
        var b=BlockPos.containing(second.x,home.getY(),second.z);
        if(a.equals(b)||a.distSqr(home)>p.radius()*p.radius()||b.distSqr(home)>p.radius()*p.radius()
                ||!clearOf(start,first,center,p.never()+1)||!clearOf(first,second,center,p.never()+1)) return false;
        var sea=w.sea();
        if(!open(sea,start,first,w.height(),p.ring())||!open(sea,first,second,w.height(),p.ring())) return false;
        var claims=w.claims();
        if(!claims.claim(a,p.kind(),who,p.capacity(),w.now())) return false;
        if(!claims.claim(b,p.kind(),who,p.capacity(),w.now())) {
            claims.release(a,p.kind(),who);
            return false;
        }
        cells.add(a);cells.add(b);
        points.add(first);points.add(second);
        return true;
    }

    private Vec3 point(double y,double radius,double angle) {
        return new Vec3(center.x+Math.cos(angle)*radius,y,center.z+Math.sin(angle)*radius);
    }

    /** Check along the approach and turn at selection time only. A waterlogged
     *  solid is not a clear wing lane. Never query a missing chunk for its block. */
    private static boolean open(Sea sea,Vec3 from,Vec3 to,double height,int ring) {
        Sea water=sea instanceof LevelSea live?(x,y,z)->{
            var cell=new BlockPos(x,y,z);
            return live.level().hasChunkAt(cell)&&live.level().getBlockState(cell).is(Blocks.WATER);
        }:sea;
        int n=(int)Math.ceil(from.distanceTo(to));
        for(int i=1;i<=n;i++) {
            var pos=BlockPos.containing(from.lerp(to,(double)i/n).add(0,height*.5,0));
            int x=pos.getX(),y=pos.getY(),z=pos.getZ();
            if(!ringClear(water,x,y,z,ring)||!ringClear(water,x,y,z,1)
                    ||!water.water(x,y-1,z)||!water.water(x,y+1,z)) return false;
        }
        return true;
    }
}
