package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;

/** A startled springbok pronks. Neighbours see it leave the ground before they follow. */
public final class Springbok extends SavannaGrazer implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        freshCoat=false; // An unmarked resident from before the field draw keeps its original coat.
        super.readAdditionalSaveData(input);
    }

    private static final EntityDataAccessor<Boolean> LEAP=SynchedEntityData.defineId(Springbok.class,EntityDataSerializers.BOOLEAN);
    private int signalId,quietUntil;
    private long answerAt=-1;
    private boolean alert;
    public float flare,flareO;

    public Springbok(EntityType<? extends Springbok> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,16).add(Attributes.MOVEMENT_SPEED,.32);
    }
    @Override public float getAgeScale() {return isBaby()?.56F:1F;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LEAP,false);
    }
    public boolean pronking() {return entityData.get(LEAP);}
    @Override protected SoundEvent getAmbientSound() {return pronking()?null:BigFaunaCall.SPRINGBOK_BLEAT.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.SPRINGBOK_CRY.event();}
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(2,new Pronk());
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            flareO=flare;
            flare=Mth.approach(flare,pronking()?1:0,pronking()?.25F:.18F);
        }
    }
    private boolean ready() {
        return isAlive()&&onGround()&&!isInWater()&&!isPassenger()&&!isVehicle()&&!mayBeLeashed();
    }
    private boolean room() {
        return level().noCollision(this,getBoundingBox().expandTowards(0,2.25,0));
    }
    private void respond(Springbok leader) {
        if(answerAt<0&&!pronking()&&tickCount>=quietUntil&&ready()&&!isInLove()
                &&distanceToSqr(leader)<=81&&hasLineOfSight(leader)) {
            signalId=leader.getId();
            answerAt=level().getGameTime()+3+(int)(distanceTo(leader)*.8);
        }
    }
    // Allow one goal poll of slack, but never replay an alarm after panic or an unloaded chunk.
    private Springbok signal() {
        if(level().getGameTime()>answerAt+3||!ready()||isInLove())return null;
        return level().getEntity(signalId) instanceof Springbok leader&&leader.isAlive()&&leader.pronking()
                &&distanceToSqr(leader)<=100&&hasLineOfSight(leader)?leader:null;
    }
    private final class Pronk extends Goal {
        int lastCheck=-10,until;
        Pronk() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(answerAt>=0) {
                if(signal()!=null)return true;
                answerAt=-1;
                return false;
            }
            if(tickCount<quietUntil||tickCount-lastCheck<7)return false;
            lastCheck=tickCount;
            if(danger(6)==null) {
                alert=false;
                return false;
            }
            if(alert||!ready()||!room())return false;
            alert=true;
            return true;
        }
        @Override public void start() {
            getNavigation().stop();
            if(answerAt<0)leap();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            if(answerAt<0)return;
            Springbok leader=signal();
            if(leader==null) {
                answerAt=-1;
                return;
            }
            // Even under low branches a follower can look up. Only a real jump relays the wave.
            getLookControl().setLookAt(leader,32,22);
            if(level().getGameTime()>=answerAt) {
                answerAt=-1;
                if(room())leap();
            }
        }
        private void leap() {
            quietUntil=tickCount+136;
            until=tickCount+24;
            entityData.set(LEAP,true);
            setDeltaMovement(0,isBaby()?.48:.55,0);
            needsSync=true;
            playSound(BigFaunaCall.SPRINGBOK_HUFF.event(),.18F,getVoicePitch());
            for(var neighbour:level().getEntitiesOfClass(Springbok.class,getBoundingBox().inflate(9,4,9)))
                if(neighbour!=Springbok.this&&neighbour.isAlive())neighbour.respond(Springbok.this);
        }
        @Override public boolean canContinueToUse() {
            return answerAt>=0||pronking()&&tickCount<until&&!onGround()&&!isInWater();
        }
        @Override public void stop() {
            answerAt=-1;
            entityData.set(LEAP,false);
        }
    }
}
