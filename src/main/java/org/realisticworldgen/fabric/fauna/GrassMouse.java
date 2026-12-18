package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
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
    private int startledUntil;
    public float sniff,sniffO;
    public GrassMouse(EntityType<? extends GrassMouse> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.24);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LISTEN,false);
    }
    public boolean listening() {return entityData.get(LISTEN);}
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
        return isAlive()&&!isLeashed()&&!hasCustomName()&&!isPassenger()&&!isInWater()&&!isPersistenceRequired();
    }
    void flush(Vec3 from) {
        if(!exposed()||!onGround()||isNoAi())return;
        startledUntil=tickCount+32;
        navigation.stop();
        playSound(BigFaunaCall.GRASS_MOUSE_RUSTLE.event(),.23F,1.15F);
        var away=position().subtract(from).multiply(1,0,1).normalize();
        setDeltaMovement(away.scale(.14).add(0,.21,0));
        needsSync=true;
    }
    private boolean grass(BlockPos cell) {
        var state=level().getBlockState(cell);
        return state.is(Blocks.TALL_GRASS)||state.is(Blocks.SHORT_GRASS);
    }
    private final class Cover extends Goal {
        private int checkAt,until;
        private BlockPos shelter;
        Cover() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(tickCount<checkAt||tickCount<startledUntil||isLeashed()||!onGround())return false;
            checkAt=tickCount+80+random.nextInt(50);
            for(var cell:BlockPos.withinManhattan(blockPosition(),4)) {
                if(Math.abs(cell.getY()-getBlockY())<=1&&grass(cell)&&level().getBlockState(cell.below()).isSolid()) {
                    shelter=cell.immutable();
                    return true;
                }
            }
            return false;
        }
        @Override public void start() {
            until=tickCount+69;
            navigation.moveTo(shelter.getX()+.5,shelter.getY(),shelter.getZ()+.5,1.21);
        }
        @Override public boolean canContinueToUse() {
            return tickCount<until&&tickCount>=startledUntil&&grass(shelter)&&!isLeashed();
        }
        @Override public void tick() {
            if(distanceToSqr(Vec3.atBottomCenterOf(shelter))<.68) {
                navigation.stop();
                entityData.set(LISTEN,true);
            }
        }
        @Override public void stop() {navigation.stop();entityData.set(LISTEN,false);}
    }
}
