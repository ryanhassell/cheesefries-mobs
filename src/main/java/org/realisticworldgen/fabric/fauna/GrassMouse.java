package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import java.util.EnumSet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Cover, stillness and a quick escape when the grass is disturbed. */
public final class GrassMouse extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> LISTEN=SynchedEntityData.defineId(GrassMouse.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> FORAGE=SynchedEntityData.defineId(GrassMouse.class,EntityDataSerializers.LONG);
    private int startledUntil,nextForage;
    public float sniff,sniffO;
    public GrassMouse(EntityType<? extends GrassMouse> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.24);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LISTEN,false);
        data.define(FORAGE,-1L);
    }
    public boolean listening() {return entityData.get(LISTEN);}
    public float forageTicks(float partial) {
        long start=entityData.get(FORAGE);
        if(start<0||!listening()||!isAlive()||isNoAi()||isBaby()||isPassenger()||isVehicle()||hurtTime>0)return -1;
        long age=level().getGameTime()-start;
        return age>=0&&age<GrassMouseForage.END?age+partial:-1;
    }
    private void leaveCover() {
        entityData.set(FORAGE,-1L);
        entityData.set(LISTEN,false);
    }
    @Override protected float getSoundVolume() {return .19F;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.GRASS_MOUSE_RUSTLE.event();}
    @Override public int getAmbientSoundInterval() {return 370;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.GRASS_MOUSE_SQUEAK.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.52));
        goalSelector.addGoal(2,new Cover());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.91,87));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            sniffO=sniff;
            sniff=Mth.approach(sniff,listening()?1:0,.16F);
        }
    }
    boolean exposed() {
        return isAlive()&&!mayBeLeashed()&&!hasCustomName()&&!isPassenger()&&!isInWater()&&!isPersistenceRequired();
    }
    void flush(Vec3 from) {
        if(!exposed()||!onGround()||isNoAi())return;
        startledUntil=tickCount+32;
        leaveCover();
        navigation.stop();
        playSound(BigFaunaCall.GRASS_MOUSE_RUSTLE.event(),.23F,1.15F);
        var away=position().subtract(from).multiply(1,0,1).normalize();
        setDeltaMovement(away.scale(.14).add(0,.21,0));
        needsSync=true;
    }
    private final class Cover extends Goal {
        private int checkAt,until,still;
        private boolean rustled;
        private BlockPos shelter;
        Cover() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(level().isClientSide()||tickCount<checkAt||!safe()||!onGround())return false;
            checkAt=tickCount+80+random.nextInt(50);
            for(var cell:BlockPos.withinManhattan(blockPosition(),4)) {
                if(Math.abs(cell.getY()-getBlockY())<=1&&GrassMouseForage.grass(level(),cell)&&level().getBlockState(cell.below()).isSolid()) {
                    shelter=cell.immutable();
                    return true;
                }
            }
            return false;
        }
        @Override public void start() {
            until=tickCount+69;
            still=0;
            rustled=false;
            if(!near())navigation.moveTo(shelter.getX()+.5,shelter.getY(),shelter.getZ()+.5,1.21);
        }
        private boolean safe() {
            return tickCount>=startledUntil&&isAlive()&&!isNoAi()&&!isLeashed()&&!isPassenger()
                    &&!isVehicle()&&!isInWater()&&!isOnFire()&&hurtTime==0;
        }
        private boolean near() {return distanceToSqr(Vec3.atBottomCenterOf(shelter))<.68;}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return tickCount<until&&safe()&&GrassMouseForage.grass(level(),shelter);
        }
        @Override public void tick() {
            if(!canContinueToUse()||!near()||!onGround()) {
                still=0;
                leaveCover();
                return;
            }
            navigation.stop();
            entityData.set(LISTEN,true);
            if(isBaby()||getDeltaMovement().horizontalDistanceSqr()>.0025) {
                still=0;
                entityData.set(FORAGE,-1L);
                return;
            }
            boolean active=entityData.get(FORAGE)>=0;
            if(!active&&!GrassMouseForage.ready(++still,until-tickCount,tickCount,nextForage))return;
            if(!GrassMouseForage.canGather(level(),shelter,position())||active&&forageTicks(0)<0) {
                still=0;
                entityData.set(FORAGE,-1L);
                return;
            }
            if(!active) {
                nextForage=tickCount+300+random.nextInt(161);
                entityData.set(FORAGE,level().getGameTime());
            } else if(!rustled&&forageTicks(0)==GrassMouseForage.DIP) {
                rustled=true;
                playSound(BigFaunaCall.GRASS_MOUSE_RUSTLE.event(),.13F,.91F);
            }
        }
        @Override public void stop() {navigation.stop();leaveCover();}
    }
}
