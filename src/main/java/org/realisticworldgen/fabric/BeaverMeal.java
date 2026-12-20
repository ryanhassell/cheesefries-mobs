package org.realisticworldgen.fabric;

import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

/** A brief offer from an adult's first bank bite. Nothing is put into either
 * animal's inventory or into the colony's wood ledger. */
public record BeaverMeal(UUID adult,long bite,Vec3 giver,Vec3 kit) {
    static final int FIRST=14,WINDOW=4,COOLDOWN=1200;
    public static final int PASS=10,DURATION=20;

    boolean fresh(long now) {return now>=bite&&now<=bite+WINDOW;}

    static float time(long start,long now,float partial) {
        long age=now-start;
        return start>=0&&age>=0&&age<DURATION?age+partial:-1;
    }

    public static boolean pose(boolean young,Doing doing) {
        return doing==(young?Doing.IDLE:Doing.GNAW);
    }

    static boolean sameFamily(BlockPos dam,BlockPos otherDam,BlockPos lodge,BlockPos otherLodge) {
        if(dam!=null&&otherDam!=null)return dam.equals(otherDam);
        if(lodge!=null&&otherLodge!=null)return lodge.equals(otherLodge);
        return dam==null&&otherDam==null&&lodge==null&&otherLodge==null;
    }

    static boolean inReach(Vec3 giver,Vec3 kit) {
        double gap=giver.subtract(kit).horizontalDistanceSqr();
        return Math.abs(giver.y-kit.y)<.035&&gap>=1.40*1.40&&gap<=1.66*1.66;
    }

    boolean stillHere(Vec3 a,Vec3 b) {
        return giver.distanceToSqr(a)<.0009&&kit.distanceToSqr(b)<.0009&&inReach(a,b);
    }

    /** The upright adult and both animals' heads must fit on the same dry bank. */
    boolean clear(Predicate<BlockPos> open) {
        var sweep=new AABB(giver.add(0,.04,0),kit.add(0,1.15,0)).inflate(.30,0,.30);
        for(var cell:BlockPos.betweenClosed(BlockPos.containing(sweep.minX,sweep.minY,sweep.minZ),
                BlockPos.containing(sweep.maxX,sweep.maxY,sweep.maxZ)))
            if(!open.test(cell))return false;
        return true;
    }

    float bearing(boolean young) {
        Vec3 toward=young?giver.subtract(kit):kit.subtract(giver);
        return (float)Math.toDegrees(Math.atan2(-toward.x,toward.z));
    }

    /** Endpoints measured from the two posed muzzles during the handoff. */
    public Vec3 mouth(boolean young) {
        Vec3 toward=kit.subtract(giver).multiply(1,0,1).normalize();
        return young?kit.add(toward.scale(-.413)).add(0,.407,0):giver.add(toward.scale(.858)).add(0,.387,0);
    }

    private static float smooth(float t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }

    public static float reach(float time) {
        return smooth(time/8)*smooth((DURATION-time)/8);
    }

    public static float sit(float time) {
        return smooth(time/7)*smooth((DURATION-time)/5);
    }
}
