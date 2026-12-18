package org.realisticworldgen.fabric.mercury;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** A short, nonlethal aftereffect of contact with a lurker. Milk clears it normally. */
public final class MercuryPoisoning extends MobEffect {
    static final int DURATION = 160;
    static final int PERIOD = 40;

    MercuryPoisoning() {
        super(MobEffectCategory.HARMFUL, 0x9AA9BD);
    }

    @Override public boolean shouldApplyEffectTickThisTick(int remaining, int amplifier) {
        return remaining > 0 && remaining % PERIOD == 1;
    }

    static float dose(float health) {
        return Math.clamp(health - 1.0F, 0.0F, 1.0F);
    }

    @Override public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) return true;
        float damage = dose(entity.getHealth());
        if (damage > 0) entity.hurtServer(level, level.damageSources().magic(), damage);
        return true;
    }
}
