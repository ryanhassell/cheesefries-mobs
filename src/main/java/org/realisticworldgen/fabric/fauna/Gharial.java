package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.pathfinder.PathType;

/** Follows a fish in the river and sweeps past it. No attack goal targets a swimmer. */
public final class Gharial extends PathfinderMob {
    private static final EntityDataAccessor<Integer> STROKE=SynchedEntityData.defineId(Gharial.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> BASKING=SynchedEntityData.defineId(Gharial.class,EntityDataSerializers.BOOLEAN);
    public float swim,swimO,sweep,sweepO,jaw,jawO,bask,baskO;
    private boolean freshCoat=true;
    public Gharial(EntityType<? extends Gharial> type,Level level) {
        super(type,level);
        setPathfindingMalus(PathType.WATER,0);
    }
    boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }
    // Old residents can lack the coat attachment. A load must never become a new draw.
    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,28).add(Attributes.MOVEMENT_SPEED,.17);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STROKE,0);
        data.define(BASKING,false);
    }
    boolean basking() {return entityData.get(BASKING);}
    void setBasking(boolean value) {entityData.set(BASKING,value);}
    public int stroke() {return entityData.get(STROKE);}
    @Override public int getMaxAirSupply() {return 2800;}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            swimO=swim;
            sweepO=sweep;
            jawO=jaw;
            int age=Math.abs(stroke());
            baskO=bask;
            bask=GharialBankGoal.ease(bask,basking()&&onGround()&&!isInWater()&&hurtTime==0,age);
            swim=Mth.approach(swim,isInWater()?1:0,.12F);
            float bend=age==0?0:age<=8?age/8F:age<15?1-(age-8)*.34F:-1;
            sweep=Mth.approach(sweep,bend*Math.signum(stroke()),age==0?.085F:.36F);
            jaw=Mth.approach(jaw,age>=5&&age<=11?1:0,.42F);
        } else {
            if(isNoAi()&&basking())setBasking(false);
            if(isInWater()&&stroke()==0&&getAirSupply()<2500)
                setDeltaMovement(getDeltaMovement().add(0,.038,0));
        }
    }
    @Override protected float getSoundVolume() {return .22F;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.GHARIAL_HUFF.event();}
    @Override protected SoundEvent getAmbientSound() {return isInWater()?null:BigFaunaCall.GHARIAL_EXHALE.event();}
    @Override public int getAmbientSoundInterval() {return 453;}
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new Sweep());
        goalSelector.addGoal(3,new GharialBankGoal(this));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.83,92));
    }
    private final class Sweep extends Goal {
        private AbstractFish fish;
        private int age,sign,ready,elapsed;
        private Vec3 aim;
        Sweep() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(tickCount<ready||isLeashed()||isPassenger()||getAirSupply()<350)return false;
            ready=tickCount+22;
            fish=RiverHunt.nearest(Gharial.this,7);
            return fish!=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return elapsed<168&&!isLeashed()&&!isPassenger()&&age<20&&getAirSupply()>120
                    &&(age!=0||RiverHunt.wild(Gharial.this,fish)&&distanceToSqr(fish)<100);
        }
        @Override public void start() {
            age=elapsed=0;
            navigation.stop();
            sign=random.nextBoolean()?1:-1;
        }
        @Override public void stop() {
            entityData.set(STROKE,0);
            fish=null;
            ready=tickCount+(age>0?340:35);
        }
        @Override public void tick() {
            elapsed++;
            if(age==0) {
                var delta=fish.position().subtract(position());
                aim=delta.multiply(1,0,1).normalize();
                setYRot((float)(Mth.atan2(aim.z,aim.x)*Mth.RAD_TO_DEG)-90);
                setYBodyRot(getYRot());
                setYHeadRot(getYRot());
                if(isInWater()&&delta.horizontalDistanceSqr()<=4.45&&Math.abs(delta.y)<.66&&hasLineOfSight(fish)) {
                    age=1;
                } else {
                    double lift=isInWater()?Math.clamp(delta.y*.18+.021,-.11,.12):getDeltaMovement().y;
                    setDeltaMovement(aim.scale(isInWater()?.153:.088).add(0,lift,0));
                    return;
                }
            }
            setDeltaMovement(0,isInWater()?.014:getDeltaMovement().y,0);
            entityData.set(STROKE,sign*age);
            if(age++==12) {
                playSound(BigFaunaCall.GHARIAL_SWISH.event(),.24F,1);
                var delta=fish.position().subtract(position());
                if(isInWater()&&delta.horizontalDistanceSqr()<5.06&&Math.abs(delta.y)<.84
                        &&delta.dot(aim)>.25&&Math.abs(delta.x*aim.z-delta.z*aim.x)<.89)RiverHunt.bite(Gharial.this,fish);
            }
        }
    }
}
