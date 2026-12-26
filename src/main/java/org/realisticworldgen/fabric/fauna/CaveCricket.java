package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** Wingless cave hopper. Quiet approaches and a mushroom let a player get close. */
public final class CaveCricket extends PathfinderMob {
    private int nextHop;

    public CaveCricket(EntityType<? extends CaveCricket> type, Level level) {
        super(type, level);
    }

    static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 3)
                .add(Attributes.MOVEMENT_SPEED, .20)
                .add(Attributes.FOLLOW_RANGE, 10)
                .add(Attributes.TEMPT_RANGE)
                .add(Attributes.SAFE_FALL_DISTANCE, 9);
    }

    static boolean checkSpawnRules(EntityType<CaveCricket> type, LevelAccessor level, EntitySpawnReason reason,
                                   BlockPos pos, RandomSource random) {
        if (reason != EntitySpawnReason.NATURAL && reason != EntitySpawnReason.CHUNK_GENERATION) return true;
        var floor = level.getBlockState(pos.below());
        return floor.isSolid() && floor.getFluidState().isEmpty() && level.getBlockState(pos).isAir()
                && level.getBrightness(LightLayer.SKY, pos) == 0
                && level.getBrightness(LightLayer.BLOCK, pos) <= 7;
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.4));
        goalSelector.addGoal(2, new TemptGoal(this, 1.1, stack -> stack.is(Items.BROWN_MUSHROOM), false));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, .85, 75));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    @Override public void aiStep() {
        super.aiStep();
        if (level().isClientSide() || !isEffectiveAi() || !onGround() || isInWater()
                || tickCount < nextHop || (tickCount + getId()) % 5 != 0) return;
        var player = level().getNearestPlayer(this, 3.5);
        if (player == null || player.isSpectator() || player.isShiftKeyDown()
                || player.isHolding(Items.BROWN_MUSHROOM) || !getSensing().hasLineOfSight(player)) return;
        Vec3 away = position().subtract(player.position()).multiply(1, 0, 1).normalize();
        if (!level().noCollision(this, getBoundingBox().move(away.scale(.45)).move(0, .65, 0))) return;
        getNavigation().stop();
        setDeltaMovement(away.scale(.26).add(0, .39, 0));
        playSound(SoundEvents.SILVERFISH_STEP, .10F, 1.2F);
        nextHop = tickCount + 35 + random.nextInt(35);
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.SILVERFISH_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.SILVERFISH_DEATH; }
    @Override protected float getSoundVolume() { return .09F; }
}
