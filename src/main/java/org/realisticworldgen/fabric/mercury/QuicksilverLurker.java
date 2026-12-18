package org.realisticworldgen.fabric.mercury;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** A low pool of living quicksilver that slides toward players, then surges across the last few blocks. */
public final class QuicksilverLurker extends Monster {
    private int surgeCooldown;

    public QuicksilverLurker(EntityType<? extends QuicksilverLurker> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, 16).add(Attributes.MOVEMENT_SPEED, .21)
                .add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.FOLLOW_RANGE, 18)
                .add(Attributes.KNOCKBACK_RESISTANCE, .35);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, false));
        goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, .72));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 7));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (surgeCooldown > 0) {
            surgeCooldown--;
            return;
        }
        var target = getTarget();
        if (target == null || !onGround() || !canAttack(target)) return;
        var offset = target.position().subtract(position());
        double d2 = offset.horizontalDistanceSqr();
        if (d2 < 4 || d2 > 16 || Math.abs(offset.y) > 1 || !getSensing().hasLineOfSight(target)) return;
        double speed = .48 / Math.sqrt(d2);
        setDeltaMovement(offset.x * speed, .08, offset.z * speed);
        surgeCooldown = 50;
    }

    @Override public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (!super.doHurtTarget(level, target)) return false;
        if (target instanceof LivingEntity living && living.isAlive()) {
            living.addEffect(new MobEffectInstance(MercuryContent.POISONING, MercuryPoisoning.DURATION), this);
        }
        return true;
    }
}
