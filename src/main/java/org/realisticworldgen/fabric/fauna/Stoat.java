package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.storage.ValueInput;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.EnumSet;

public final class Stoat extends PathfinderMob implements SmallFauna, ShinyCharm.FreshFieldHost {
    public enum Activity {FORAGE, ALERT, STALK, POUNCE}
    private static final Activity[] STATES=Activity.values();
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(Stoat.class,EntityDataSerializers.BYTE);
    private boolean stocked;
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    // A resident saved before this field slot can legitimately have no coat attachment.
    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    private float previous,alert;

    public Stoat(EntityType<? extends Stoat> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,0.315)
                .add(Attributes.ATTACK_DAMAGE,4).add(Attributes.FOLLOW_RANGE,16).add(Attributes.TEMPT_RANGE,8);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STATE,(byte)0);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override protected SoundEvent getAmbientSound() {return SoundEvents.FOX_AMBIENT;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return SoundEvents.FOX_HURT;}
    @Override public int getAmbientSoundInterval() {return 540;}
    @Override protected float getSoundVolume() {return .09F;}

    public Activity activity() {return STATES[entityData.get(STATE)];}
    private void act(Activity phase) {entityData.set(STATE,(byte)phase.ordinal());}
    public float alert(float partial) {return Mth.lerp(partial,previous,alert);}
    @Override public boolean isPickable() {return !CompanionShoulder.riding(this)&&super.isPickable();}
    @Override public boolean canBeLeashed() {return !CompanionShoulder.riding(this)&&super.canBeLeashed();}
    @Override public boolean canUsePortal(boolean passengers) {
        return !CompanionShoulder.riding(this)&&super.canUsePortal(passengers);
    }
    @Override public boolean isPushable() {return !CompanionShoulder.riding(this)&&super.isPushable();}

    @Override public void aiStep() {
        if(CompanionShoulder.tick(this))return;
        super.aiStep();
        previous=alert;
        alert=Mth.approach(alert,activity()==Activity.ALERT?1:0,.16F);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        WildCompanions.register(this,goalSelector);
        goalSelector.addGoal(1,new PanicGoal(this,1.38));
        goalSelector.addGoal(2,new TemptGoal(this,1.05,stack->WildCompanions.likes(this,stack),false));
        goalSelector.addGoal(2,new Hunt());
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.87,80));
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }

    // Rocks guide a wandering stoat without ruling out flat, snowy or wooded country.
    @Override public float getWalkTargetValue(BlockPos pos,LevelReader view) {
        return SnowCountry.rock(view.getBlockState(pos.below()))?4:super.getWalkTargetValue(pos,view);
    }

    static boolean prey(Mob mob) {
        if(!(mob instanceof GrassMouse||mob instanceof SnowshoeHare||mob.getType()==EntityTypes.RABBIT))return false;
        return mob.isAlive()&&!mob.isBaby()&&!mob.isPassenger()&&!mob.isInWater()
                &&!mob.isPersistenceRequired()&&WildPrey.ok(mob);
    }

    private final class Hunt extends Goal {
        private Mob victim;
        private int nextScan,deadline,nextMove,listen,flight;
        Hunt() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}

        private boolean free() {
            return isAlive()&&hurtTime==0&&!isOnFire()&&!isInWater()&&!isInLava()
                    &&!mayBeLeashed()&&!isPassenger()&&!isVehicle()&&!isNoAi()
                    &&!WildCompanions.bonded(Stoat.this)&&!WildCompanions.eating(Stoat.this);
        }

        @Override public boolean canUse() {
            if(tickCount<nextScan||!free()||!onGround())return false;
            nextScan=tickCount+40+random.nextInt(20);
            double nearest=100;
            victim=null;
            for(var mob:level().getEntitiesOfClass(Mob.class,getBoundingBox().inflate(10,2,10),Stoat::prey)) {
                double gap=distanceToSqr(mob);
                if(gap>=nearest||!hasLineOfSight(mob))continue;
                if(mob instanceof SnowshoeHare hare&&!HareHuntGoal.spotted(hare,hare.onSnow(),hare.moving(),Math.sqrt(gap)))continue;
                nearest=gap;
                victim=mob;
            }
            return victim!=null;
        }

        @Override public void start() {
            navigation.stop();
            deadline=tickCount+120;
            nextMove=flight=0;
            listen=16;
            act(Activity.ALERT);
        }
        @Override public boolean canContinueToUse() {
            return victim!=null&&free()&&tickCount<deadline&&victim.level()==level()&&prey(victim)&&distanceToSqr(victim)<196;
        }
        @Override public void stop() {
            navigation.stop();
            nextScan=tickCount+(flight>0?1200:100);
            victim=null;
            act(Activity.FORAGE);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            if(!canContinueToUse())return;
            getLookControl().setLookAt(victim,36,23);
            if(activity()==Activity.POUNCE) {
                if(++flight<3||!onGround())return;
                deadline=tickCount;
                // Recheck wild status at contact. A lead, name tag or a wall always protects the prey.
                if(distanceToSqr(victim)<1.96&&hasLineOfSight(victim)&&level() instanceof ServerLevel server
                        &&doHurtTarget(server,victim)&&!victim.isAlive())heal(2);
                return;
            }
            if(listen>0) {listen--;return;}
            act(Activity.STALK);
            var delta=victim.position().subtract(position());
            if(delta.lengthSqr()>6.25||Math.abs(delta.y)>.55||!hasLineOfSight(victim)) {
                if(tickCount>=nextMove) {navigation.moveTo(victim,1.14);nextMove=tickCount+9;}
                return;
            }
            if(!onGround()||!level().noCollision(Stoat.this,getBoundingBox().expandTowards(delta.x,.85,delta.z)))return;
            navigation.stop();
            act(Activity.POUNCE);
            deadline=tickCount+22;
            setDeltaMovement(delta.x/4.8,.31,delta.z/4.8);
            needsSync=true;
        }
    }
}
