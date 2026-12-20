package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/** A short, visible route between loaded, clear banks. No chunk loads or changes to the river. */
abstract class BankWalker extends PathfinderMob {
    static final int LAND=0,ENTER=1,WATER=2,LEAVE=3;
    private static final EntityDataAccessor<Integer> STAGE=SynchedEntityData.defineId(BankWalker.class,EntityDataSerializers.INT);
    private int readyAt;
    private int dangerUntil;
    boolean alarmed() {return dangerUntil>tickCount;}
    @Override public boolean hurtServer(ServerLevel level,net.minecraft.world.damagesource.DamageSource source,float amount) {
        boolean hit=super.hurtServer(level,source,amount);
        if(hit) {
            dangerUntil=tickCount+110;
            readyAt=0;
        }
        return hit;
    }
    BankWalker(EntityType<? extends BankWalker> type,Level level) {
        super(type,level);
        setPathfindingMalus(PathType.WATER,0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STAGE,LAND);
    }
    public final int stage() {return entityData.get(STAGE);}
    final void stage(int s) {entityData.set(STAGE,s);}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,journey());
        goalSelector.addGoal(1,new PanicGoal(this,1.33));
        goalSelector.addGoal(2,new FloatGoal(this));
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.85));
        goalSelector.addGoal(5,new RandomLookAroundGoal(this));
    }
    abstract Trip journey();
    final boolean clear(BlockPos p) {
        return level().hasChunkAt(p)&&level().getBlockState(p).isAir()&&level().getBlockState(p.above()).isAir();
    }
    final boolean dry(BlockPos p) {
        return clear(p)&&level().getBlockState(p.below()).isFaceSturdy(level(),p.below(),Direction.UP);
    }
    final boolean water(BlockPos p) {
        return level().hasChunkAt(p)&&level().getFluidState(p).is(FluidTags.WATER)
                &&level().getBlockState(p).getCollisionShape(level(),p).isEmpty();
    }
    abstract class Trip extends Goal {
        BlockPos start,finish;
        int age;
        int limit() {return 174;}
        Trip() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        abstract boolean plan(BlockPos edge,Direction direction);
        abstract boolean hours(ServerLevel level);
        private boolean free() {
            return !isLeashed()&&!isPassenger()&&!isVehicle()&&getAirSupply()>95;
        }
        @Override public boolean canUse() {
            if(tickCount<readyAt||!free()||!onGround()||isInWater()||!(level() instanceof ServerLevel server))return false;
            readyAt=tickCount+52+getRandom().nextInt(41);
            if(!hours(server))return false;
            start=blockPosition();
            for(var dir:Direction.Plane.HORIZONTAL) {
                var edge=start;
                for(int d=0;d<5&&dry(edge);d++,edge=edge.relative(dir)) {
                    if(water(edge.relative(dir).below())&&plan(edge,dir))return true;
                }
            }
            return false;
        }
        @Override public void start() {
            navigation.stop();
            age=0;
            stage(ENTER);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return stage()!=LAND&&(hurtTime==0||age<12||alarmed()&&BankWalker.this instanceof Tapir)&&age<limit()&&free()&&dry(finish)&&distanceToSqr(Vec3.atBottomCenterOf(start))<225;
        }
        final double range(BlockPos p) {
            return position().subtract(Vec3.atBottomCenterOf(p)).horizontalDistance();
        }
        final void steer(BlockPos p,double speed,double rise) {
            var diff=Vec3.atBottomCenterOf(p).subtract(position()).multiply(1,0,1);
            double distance=diff.horizontalDistance();
            if(distance>.12) {
                setYRot((float)(Mth.atan2(diff.z,diff.x)*Mth.RAD_TO_DEG)-90);
                setYBodyRot(getYRot());
                setYHeadRot(getYRot());
            }
            var drift=diff.normalize().scale(Math.min(speed,distance*.35));
            setDeltaMovement(drift.x,rise,drift.z);
        }
        final double lift(double y) {
            return Math.clamp(.049+(y-getY())*.26,-.11,.16);
        }
        final void land() {
            if(!isInWater()&&onGround()&&range(finish)<.86) {
                stage(LAND);
                setDeltaMovement(0,getDeltaMovement().y,0);
                return;
            }
            double rise=getDeltaMovement().y;
            if(isInWater())rise=range(finish)<1.7&&getY()<finish.getY()?.24:lift(finish.getY()-.55);
            steer(finish,.143,rise);
        }
        @Override public void stop() {
            stage(LAND);
            readyAt=tickCount+490+getRandom().nextInt(290);
        }
    }
}
