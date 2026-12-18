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

/** A protective turn presents the hind hooves. The stamp is a warning and does no damage. */
public final class PlainsZebra extends SavannaGrazer {
    private static final EntityDataAccessor<Byte> POSE=SynchedEntityData.defineId(PlainsZebra.class,EntityDataSerializers.BYTE);
    private int nextAlarm;
    public float guard,guardO,graze,grazeO;
    public int stamp;

    public PlainsZebra(EntityType<? extends PlainsZebra> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,26).add(Attributes.MOVEMENT_SPEED,.285);
    }
    @Override public float getAgeScale() {return isBaby()?.62F:1F;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSE,(byte)0);
    }
    public boolean guarding() {return entityData.get(POSE)==1;}
    public boolean sheltering() {return entityData.get(POSE)==2;}
    public boolean grazing() {return entityData.get(POSE)==3;}
    @Override protected SoundEvent getAmbientSound() {return guarding()?null:BigFaunaCall.PLAINS_ZEBRA_BARK.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.PLAINS_ZEBRA_BRAY.event();}
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(2,new Protect());
        goalSelector.addGoal(6,new Graze());
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            guardO=guard;
            grazeO=graze;
            guard=Mth.approach(guard,guarding()?1:0,.12F);
            graze=Mth.approach(graze,grazing()?1:0,.073F);
            stamp=guarding()?stamp+1:0;
        }
    }
    private final class Protect extends Goal {
        private int check;
        private double x,z,fromX,fromZ;
        Protect() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean gather() {
            if(isInWater()||isPassenger())return false;
            var danger=danger(10);
            if(danger==null)return false;
            double sx=0,sz=0;
            int adults=0,foals=0;
            for(var zebra:level().getEntitiesOfClass(PlainsZebra.class,getBoundingBox().inflate(13,4,13))) {
                if(!zebra.isAlive())continue;
                if(zebra.isBaby())foals++;
                else {adults++;sx+=zebra.getX();sz+=zebra.getZ();}
            }
            if(adults==0||foals==0)return false;
            x=sx/adults;
            z=sz/adults;
            fromX=danger.getX();
            fromZ=danger.getZ();
            return true;
        }
        @Override public boolean canUse() {
            if(tickCount<check)return false;
            check=tickCount+8;
            return gather();
        }
        @Override public boolean canContinueToUse() {
            if(isBaby()!=sheltering()||isInWater())return false;
            if(tickCount<check)return true;
            check=tickCount+8;
            if(!gather())return false;
            if(isBaby())closeRanks();
            return true;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            getNavigation().stop();
            entityData.set(POSE,(byte)(isBaby()?2:1));
            if(isBaby())closeRanks();
            else if(tickCount>=nextAlarm) {
                nextAlarm=tickCount+170;
                playSound(BigFaunaCall.PLAINS_ZEBRA_SNORT.event(),.23F,getVoicePitch());
            }
        }
        private void closeRanks() {
            if(distanceToSqr(x,getY(),z)>1.25)getNavigation().moveTo(x,getY(),z,1.32);
            else getNavigation().stop();
        }
        @Override public void tick() {
            if(isBaby())return;
            float away=(float)(Mth.atan2(getZ()-fromZ,getX()-fromX)*180/Math.PI)-90;
            setYRot(Mth.approachDegrees(getYRot(),away,17));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        @Override public void stop() {
            getNavigation().stop();
            entityData.set(POSE,(byte)0);
        }
    }
    private final class Graze extends Goal {
        private int finish;
        Graze() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            return onGround()&&!isBaby()&&random.nextInt(85)==0&&getNavigation().isDone()
                    &&level().getBlockState(blockPosition().below()).is(net.minecraft.tags.BlockTags.DIRT);
        }
        @Override public boolean canContinueToUse() {return tickCount<finish&&onGround()&&!isInWater();}
        @Override public void start() {
            finish=tickCount+63+random.nextInt(36);
            entityData.set(POSE,(byte)3);
        }
        @Override public void stop() {entityData.set(POSE,(byte)0);}
    }
}
