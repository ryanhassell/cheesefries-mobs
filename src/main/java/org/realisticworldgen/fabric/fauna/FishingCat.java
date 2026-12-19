package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A right paw disturbs the surface. The left paw flicks one wild fish back onto the bank. */
public final class FishingCat extends PathfinderMob {
    public static final int WAIT=0,TAP=1,HOOK=2;
    private static final EntityDataAccessor<Integer> PAW=SynchedEntityData.defineId(FishingCat.class,EntityDataSerializers.INT);
    public float tap,tapO,hook,hookO;
    public FishingCat(EntityType<? extends FishingCat> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,15).add(Attributes.MOVEMENT_SPEED,.267);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(PAW,WAIT);
    }
    public int paw() {return entityData.get(PAW);}
    @Override protected float getSoundVolume() {return .19F;}
    @Override public int getAmbientSoundInterval() {return 374;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.FISHING_CAT_CHUFF.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return getAmbientSound();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.34));
        goalSelector.addGoal(2,new Hook());
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.93));
        goalSelector.addGoal(5,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            tapO=tap;
            hookO=hook;
            tap=Mth.approach(tap,paw()==TAP?1:0,.24F);
            hook=Mth.approach(hook,paw()==HOOK?1:0,.28F);
        }
    }
    private final class Hook extends Goal {
        private AbstractFish fish;
        private int next,age,swipe;
        private Vec3 feet,mark;
        Hook() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE));}
        @Override public boolean canUse() {
            if(tickCount<next||isLeashed()||isPassenger()||!onGround()||isInWater())return false;
            next=tickCount+18;
            fish=RiverHunt.nearest(FishingCat.this,3.5);
            return fish!=null&&Math.abs(fish.getY()-getY())<1.31;
        }
        @Override public void start() {
            navigation.stop();
            feet=position();
            age=swipe=0;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return !isLeashed()&&!isPassenger()&&onGround()&&!isInWater()&&distanceToSqr(feet)<.35
                    &&age<92&&swipe<12&&(swipe>0||RiverHunt.wild(FishingCat.this,fish)&&distanceToSqr(fish)<24);
        }
        @Override public void stop() {
            fish=null;
            next=tickCount+(swipe>0?520:75);
            entityData.set(PAW,WAIT);
        }
        @Override public void tick() {
            age++;
            if(swipe!=0) {
                if(++swipe==5&&RiverHunt.wild(FishingCat.this,fish)&&fish.distanceToSqr(mark)<.72
                        &&distanceToSqr(fish)<2.2&&hasLineOfSight(fish)) {
                    var delta=position().subtract(fish.position());
                    fish.getNavigation().stop();
                    fish.setDeltaMovement(delta.multiply(.24,0,.24).add(0,.52,0));
                    playSound(BigFaunaCall.FISHING_CAT_SWEEP.event(),.24F,1.02F);
                }
                return;
            }
            var delta=fish.position().subtract(position());
            setYRot((float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90);
            setYHeadRot(getYRot());
            setYBodyRot(getYRot());
            var p=position().add(delta.multiply(1,0,1).normalize().scale(.92));
            var surface=BlockPos.containing(p.x,getY()-.2,p.z);
            if(!PoolLife.water(level(),surface)||!level().getBlockState(surface.above()).isAir())return;
            int beat=age%21;
            entityData.set(PAW,beat<=9?TAP:WAIT);
            if(beat==6&&level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SPLASH,p.x,getY(),p.z,6,.1,.03,.1,.042);
                playSound(BigFaunaCall.FISHING_CAT_TAP.event(),.22F,.97F);
                fish.getNavigation().moveTo(p.x,getY()-.25,p.z,1);
            }
            if(age>=13&&beat>9&&delta.horizontalDistanceSqr()<1.34&&Math.abs(delta.y)<.85&&hasLineOfSight(fish)) {
                mark=fish.position();
                swipe=1;
                entityData.set(PAW,HOOK);
            }
        }
    }
}
