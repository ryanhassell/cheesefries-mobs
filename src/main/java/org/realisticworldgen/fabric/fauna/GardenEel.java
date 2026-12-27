package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;

/** A sand dweller. One alarm travels across a patch, delayed by distance from the nearest burrow. */
public final class GardenEel extends WaterAnimal implements SmallFauna {
    private static final EntityDataAccessor<Byte> HEIGHT=SynchedEntityData.defineId(GardenEel.class,EntityDataSerializers.BYTE);
    private static final int OPEN=40;
    private static final EntityDimensions HIDDEN=EntityDimensions.scalable(.25F,.06F).withEyeHeight(.03F);
    private boolean stocked;
    private boolean freshCoat=true;
    private long start=Long.MAX_VALUE,clear;
    private final GardenEelWake wake=new GardenEelWake();
    private float previous=1;

    public GardenEel(EntityType<? extends GardenEel> type,Level level) {
        super(type,level);
    }
    boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    // A resident saved before field markings has no decision byte. Never roll it on readmission.
    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,0)
                .add(Attributes.KNOCKBACK_RESISTANCE,1);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(HEIGHT,(byte)OPEN);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(HEIGHT.equals(key)&&(hidden()!=(getBbHeight()<.1F)))refreshDimensions();
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return hidden()?HIDDEN:super.getDefaultDimensions(pose);
    }
    public boolean hidden() {return entityData.get(HEIGHT)==0;}
    public float extension(float partial) {
        return net.minecraft.util.Mth.lerp(partial,previous,entityData.get(HEIGHT)/(float)OPEN);
    }
    @Override public boolean isPickable() {return !hidden()&&super.isPickable();}
    @Override public boolean isInvulnerableTo(ServerLevel level,DamageSource source) {
        return (hidden()&&source.getEntity()!=null&&!source.isCreativePlayer())||super.isInvulnerableTo(level,source);
    }
    @Override public boolean isPushable() {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    static boolean burrow(LevelAccessor level,BlockPos pos) {
        return level.getBlockState(pos.below()).is(BlockTags.SAND)
                &&level.getFluidState(pos).is(FluidTags.WATER)
                &&level.getBlockState(pos).getCollisionShape(level,pos).isEmpty();
    }
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        if(burrow(level(),blockPosition())) {
            setDeltaMovement(Vec3.ZERO);
            if(!level().isClientSide()) {
                BlockPos p=blockPosition();
                if(getX()!=p.getX()+.5||getY()!=p.getY()||getZ()!=p.getZ()+.5)
                    setPos(p.getX()+.5,p.getY(),p.getZ()+.5);
            }
        } else {
            // A released animal sinks to the floor. If sand is removed it cannot shelter in midwater.
            setDeltaMovement(getDeltaMovement().scale(.8).add(0,-.022,0));
            super.travelInWater(input,gravity,falling,oldY);
        }
    }

    static int delay(double distance) {return (int)Math.round(5*distance);}
    static int step(int height,boolean scared) {return scared?Math.max(0,height-4):Math.min(OPEN,height+1);}

    private void warn(ServerLevel level,Player diver,long now) {
        var patch=level.getEntitiesOfClass(GardenEel.class,getBoundingBox().inflate(6,2,6),
                e->e.isAlive()&&burrow(level,e.blockPosition())&&distanceToSqr(e)<=36);
        GardenEel first=this;
        for(var e:patch)if(e.distanceToSqr(diver)<first.distanceToSqr(diver))first=e;
        for(var e:patch) {
            int delay=delay(first.distanceTo(e));
            e.start=Math.min(e.start,now+delay);
            e.clear=Math.max(e.clear,now+delay+50);
        }
        level.playSound(null,first.blockPosition(),SoundEvents.FISH_SWIM,SoundSource.NEUTRAL,.08F,1.6F);
    }

    @Override public void aiStep() {
        previous=entityData.get(HEIGHT)/(float)OPEN;
        super.aiStep();
        if(!(level() instanceof ServerLevel server)||isNoAi())return;
        long now=server.getGameTime();
        if(!burrow(server,blockPosition())) {
            start=Long.MAX_VALUE;
            clear=0;
            wake.reset();
            entityData.set(HEIGHT,(byte)OPEN);
            return;
        }
        if(now%4==0) {
            for(Player p:server.players()) {
                if(!p.isAlive()||p.isSpectator())continue;
                // Only the burrows beneath a passing hull duck. Keep the diver's
                // wider patch alarm independent, even during wake recovery.
                if(p.getVehicle() instanceof AbstractBoat boat&&boat.isAlive()&&boat.getControllingPassenger()==p)
                    wake.pass(server,blockPosition(),boat.position(),boat.getKnownMovement(),now);
                if(!p.isInWater()||distanceToSqr(p)>16||!hasLineOfSight(p))continue;
                if(start==Long.MAX_VALUE)warn(server,p,now);
                else clear=Math.max(clear,now+50);
                break;
            }
        }
        if(now>=clear)start=Long.MAX_VALUE;
        int h=entityData.get(HEIGHT);
        int next=step(h,wake.retreat(now,start));
        if(next==0&&h>0)server.sendParticles(ParticleTypes.BUBBLE,getX(),getY()+.08,getZ(),2,.04,.02,.04,.01);
        if(h!=next)entityData.set(HEIGHT,(byte)next);
    }
}
