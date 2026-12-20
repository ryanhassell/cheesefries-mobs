package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** SF2-29. A short, committed arc over the bed. The arms spread on tick five.
 * A fleeing crab can slip out from under them. Only the hunter moves. */
final class OctopusPounce {
    static final double CENTER=.66;
    private final Vec3 launch,aim,across;
    private final double floor;
    private int nextAge;

    private OctopusPounce(Vec3 hunter,Vec3 prey,double floor) {
        launch=hunter;
        aim=prey;
        this.floor=floor;
        var line=prey.subtract(hunter).multiply(1,0,1);
        across=line.normalize().scale(Math.max(0,line.length()-CENTER));
    }
    private static final double[] ADVANCE={0,0,.13,.48,.85,1,1,1,1,1,1};
    private static final double[] LIFT={.02,.03,.10,.19,.23,.20,.13,.06,.02,.02,.02};

    record Step(Vec3 motion,boolean caught) {}

    // Never reclaim an expired or transferred reservation during the attack.
    static boolean keep(Level level,UUID prey,UUID hunter,long now,int tick) {
        if(!hunter.equals(OctopusSpots.holder(level,prey,now)))return false;
        return tick%(OctopusSpots.PREY_TICKS/2)!=0
                ||OctopusSpots.claim(level,prey,hunter,now,OctopusSpots.PREY_TICKS);
    }

    // Real support under the center, including a submerged slab. A neighboring
    // fence post or the edge of a ledge cannot support a swimming crab.
    static double bed(LevelReader sea,Vec3 feet) {
        var pos=BlockPos.containing(feet.x,feet.y-.16,feet.z);
        if(!sea.hasChunkAt(pos))return Double.NaN;
        var state=sea.getBlockState(pos);
        var shape=state.getCollisionShape(sea,pos);
        if(shape.isEmpty())return Double.NaN;
        for(var box:shape.toAabbs()) {
            double x=feet.x-pos.getX(),z=feet.z-pos.getZ(),y=pos.getY()+box.maxY;
            if(x>=box.minX&&x<box.maxX&&z>=box.minZ&&z<box.maxZ&&feet.y>=y-.001&&feet.y<=y+.16)return y;
        }
        return Double.NaN;
    }

    static OctopusPounce aim(LevelReader sea,Vec3 hunter,Vec3 prey) {
        if(hunter.distanceToSqr(prey)>Octopus.POUNCE_REACH*Octopus.POUNCE_REACH)return null;
        double floor=bed(sea,hunter);
        if(!Double.isFinite(floor)||bed(sea,prey)!=floor)return null;
        return new OctopusPounce(hunter,prey,floor);
    }

    Step step(LevelReader sea,int age,Vec3 hunter,Vec3 prey,double width,double height) {
        if(age!=nextAge||age<0||age>Octopus.POUNCE_TICKS||width>.81||height>.51
                ||hunter.distanceToSqr(launch)>.75*.75||prey.distanceToSqr(aim)>.40*.40
                ||hunter.y<floor-.001||hunter.y>floor+.36||bed(sea,prey)!=floor
                ||bed(sea,new Vec3(hunter.x,floor+.02,hunter.z))!=floor)return null;
        var next=launch.add(across.scale(ADVANCE[age])).with(Direction.Axis.Y,floor+LIFT[age]);
        var motion=next.subtract(hunter);
        if(motion.lengthSqr()>.24*.24)return null;
        // Sweep both the body and the outstretched arms. The local volume is
        // bounded before converting to cells, including on an external shove.
        var body=new AABB(hunter,next).inflate(width*.5,0,width*.5).expandTowards(0,height,0);
        var web=new AABB(next.x,floor+.02,next.z,prey.x,floor+.46,prey.z).inflate(.10,0,.10);
        if(!wet(sea,body.minmax(web)))return null;
        boolean close=age==Octopus.POUNCE_TICKS;
        if(close&&hunter.distanceToSqr(prey)>Octopus.MISS_REACH*Octopus.MISS_REACH)return null;
        nextAge++;
        return new Step(motion,close);
    }

    private static boolean wet(LevelReader sea,AABB sweep) {
        var low=BlockPos.containing(sweep.minX,sweep.minY,sweep.minZ);
        var high=BlockPos.containing(sweep.maxX,sweep.maxY,sweep.maxZ);
        if(!sea.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=sea.getBlockState(p);
            if(!state.getFluidState().is(Fluids.WATER))return false;
            var obstacle=state.getCollisionShape(sea,p);
            if(!obstacle.isEmpty()&&obstacle.bounds().move(p).intersects(sweep))return false;
        }
        return true;
    }
}
