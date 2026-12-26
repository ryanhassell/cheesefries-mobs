package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

/** Sample the working line on a harvester clearing. A strip represents traffic, not edible prey. */
final class AntTrailProbe extends Goal {
    private final GiantAnteater adult;
    private AntTrail trail;
    private int next,steps,taste;

    AntTrailProbe(GiantAnteater adult) {
        this.adult=adult;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    private boolean calm() {
        return adult.isAlive()&&!adult.isNoAi()&&adult.getScale()==1&&adult.onGround()&&!adult.isInLiquid()&&!adult.isPassenger()&&!adult.isLeashed()
                &&adult.hurtTime==0&&!adult.alarmed()&&adult.getTarget()==null&&adult.hungry();
    }

    // Limit even a diagonal step to clear air over the flat, dry disc. No path search.
    private boolean clear(ServerLevel level,AntTrail ants) {
        double d=adult.distanceToSqr(ants);
        if(d<1.2*1.2||d>(taste>0?1.7*1.7:2.5*2.5)||Math.abs(ants.getY()-adult.getY())>.01
                ||!ants.activeColony(level))return false;
        var lane=new AABB(adult.position(),ants.position()).inflate(.45,0,.45);
        var low=BlockPos.containing(lane.getMinPosition());
        var high=BlockPos.containing(lane.getMaxPosition());
        if(!level.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            if(!level.getBlockState(p).isAir())return false;
            var floor=level.getBlockState(p.below());
            if(!floor.is(Blocks.COARSE_DIRT)&&!floor.is(Blocks.GRASS_BLOCK)&&!floor.is(Blocks.DIRT))return false;
        }
        return true;
    }

    @Override public boolean canUse() {
        if(adult.tickCount<next||!(adult.level() instanceof ServerLevel level))return false;
        next=adult.tickCount+20;
        var feet=adult.blockPosition();
        if(!calm()||adult.doing()!=Doing.IDLE||!adult.getNavigation().isDone()||!level.hasChunkAt(feet)
                ||!level.getBlockState(feet.below()).is(Blocks.COARSE_DIRT))return false;
        for(var ants:level.getEntitiesOfClass(AntTrail.class,adult.getBoundingBox().inflate(2.5,.1,2.5))) {
            if(clear(level,ants)) {trail=ants;return true;}
        }
        return false;
    }

    @Override public void start() {
        next=adult.tickCount+1200;
        steps=taste=0;
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {return trail!=null&&taste<60&&(taste>0||steps<36)&&calm();}

    @Override public void tick() {
        if(!canContinueToUse()||!(adult.level() instanceof ServerLevel level)||!clear(level,trail)) {
            stop();
            return;
        }
        double dx=trail.getX()-adult.getX(),dz=trail.getZ()-adult.getZ();
        float yaw=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90;
        if(taste>0&&Math.abs(Mth.wrapDegrees(yaw-adult.yBodyRot))>12) {stop();return;}
        if(taste==0) {
            steps++;
            adult.setYRot(Mth.approachDegrees(adult.getYRot(),yaw,18));
            adult.setYHeadRot(adult.getYRot());
            adult.setYBodyRot(adult.getYRot());
            if(Math.abs(Mth.wrapDegrees(yaw-adult.getYRot()))>2)return;
            if(adult.distanceToSqr(trail)>1.53*1.53) {
                adult.getMoveControl().setWantedPosition(trail.getX(),trail.getY(),trail.getZ(),.78);
                return;
            }
            if(adult.getDeltaMovement().horizontalDistanceSqr()>.001)return;
            adult.setDoing(Doing.RAID);
        }
        adult.setDoingPhase(taste++/60F);
    }

    @Override public void stop() {
        if(taste>0&&adult.doing()==Doing.RAID) {
            adult.setDoing(Doing.IDLE);
            adult.setDoingPhase(0);
        }
        trail=null;
        taste=0;
    }
}
