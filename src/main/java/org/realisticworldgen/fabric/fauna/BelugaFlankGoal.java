package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** MF-B11. A short parallel swim at the shoulder of the adult already
 * followed by this calf. Only the calf steers. Keep the same side. */
final class BelugaFlankGoal extends Goal {
    static final int LENGTH=64, REST=180;
    private final Beluga calf;
    private Beluga adult;
    private int checkAt,until,side;
    private Order last;

    BelugaFlankGoal(Beluga calf) {
        this.calf=calf;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(!calf.isBaby()||calf.tickCount<checkAt)return false;
        checkAt=calf.tickCount+12;
        var mate=calf.motherOf();
        if(mate==null||!calf.calmForFlank()||!mate.calmForFlank()||calf.distanceToSqr(mate)>16)return false;
        var forward=Vec3.directionFromRotation(0,mate.getYRot());
        side=lateral(calf.position().subtract(mate.position()),forward)<0?-1:1;
        if(plan(mate)==null)return false;
        adult=mate;
        return true;
    }

    @Override public void start() {
        until=calf.tickCount+LENGTH;
        checkAt=until+REST;
        calf.getNavigation().stop();
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canContinueToUse() {
        return adult!=null&&calf.tickCount<until&&calf.motherOf()==adult
                &&calf.calmForFlank()&&adult.calmForFlank();
    }

    private Order plan(Beluga mate) {
        var order=steer(calf.position(),calf.getDeltaMovement(),calf.getYRot(),
                mate.position(),mate.getDeltaMovement(),mate.getYRot(),side);
        if(order==null||!clear(calf.level(),calf.position(),mate.position(),order.aim()))return null;
        return order;
    }

    @Override public void tick() {
        // An alarm or a new obstruction can arrive between selector checks.
        var order=canContinueToUse()?plan(adult):null;
        if(order==null) {stop();return;}
        var p=order.aim();
        calf.getMoveControl().setWantedPosition(p.x,p.y,p.z,order.speed());
        last=order;
    }

    @Override public void stop() {
        var move=calf.getMoveControl();
        if(last!=null&&move.hasWanted()&&last.owns(move.getWantedX(),move.getWantedY(),
                move.getWantedZ(),move.getSpeedModifier()))move.setWait();
        last=null;
        adult=null;
    }

    record Order(Vec3 aim,double speed) {
        boolean owns(double x,double y,double z,double rate) {
            return aim.x==x&&aim.y==y&&aim.z==z&&speed==rate;
        }
    }

    static double lateral(Vec3 delta,Vec3 forward) {
        return delta.x*forward.z-delta.z*forward.x;
    }

    static Order steer(Vec3 feet,Vec3 swim,float yaw,Vec3 parent,Vec3 drift,float heading,int side) {
        var f=Vec3.directionFromRotation(0,heading);
        var offset=feet.subtract(parent);
        double across=lateral(offset,f)*side,along=offset.dot(f),pace=drift.dot(f);
        // Decline a crossing, an approach from ahead, or a sharp turn.
        double closing=lateral(swim.subtract(drift),f)*side;
        if(across<1.3||across+4*closing<1.3||across>3||along< -3||along>.35||Math.abs(offset.y-.28)>.85
                ||pace<.055||pace>.21||Math.abs(drift.y)>.03||Math.abs(lateral(drift,f))>.035
                ||Vec3.directionFromRotation(0,yaw).dot(f)<.65
                ||Math.abs(swim.y)>.08||closing<-.075||swim.dot(f)<-.02)return null;
        // Match the cruise, then damp the closing speed as the calf comes
        // level. Aim ahead so SwimControl never pivots back toward the cow.
        var flank=parent.add(f.z*side*1.55,.28,-f.x*side*1.55).subtract(f.scale(.55));
        var wanted=drift.add(flank.subtract(feet).scale(.065)).add(drift.subtract(swim).scale(.55));
        if(wanted.dot(f)<.025||lateral(wanted,f)*side<-.12)return null;
        return new Order(feet.add(wanted.normalize().scale(1.7)),Math.min(1.2,wanted.length()/Beluga.SWIM_TOP));
    }

    /** Check the intervening water and the full calf box, including headroom
     * and a little coasting distance. No requests for adjacent chunk loads. */
    static boolean clear(LevelReader sea,Vec3 feet,Vec3 parent,Vec3 aim) {
        var lane=new AABB(feet,aim).minmax(new AABB(feet,parent)).inflate(.38,.08,.38).expandTowards(0,.48,0);
        var lo=BlockPos.containing(lane.minX,lane.minY,lane.minZ);
        var hi=BlockPos.containing(lane.maxX,lane.maxY,lane.maxZ);
        for(int x=lo.getX()>>4;x<=(hi.getX()>>4);x++)
            for(int z=lo.getZ()>>4;z<=(hi.getZ()>>4);z++)
                if(!sea.hasChunk(x,z))return false;
        for(var pos:BlockPos.betweenClosed(lo,hi)) {
            var state=sea.getBlockState(pos);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource())return false;
        }
        return true;
    }
}
