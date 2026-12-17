package org.realisticworldgen.fabric.volcanic;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The Embered (VOLCANIC-UNDERWORLD D3.2): a skeleton of the volcanic heat, on the Parched's pattern (an
 *  {@link AbstractSkeleton}, not a {@code Skeleton}, so powder snow never converts it to a stray).
 *
 *  <ul>
 *  <li>FIRE-PROOF: the type is {@code fireImmune()}. In 26.3 the sun-burn test ({@code Mob.isSunBurnTick}) is private,
 *      so it cannot be switched off; being fire-immune is what keeps it from burning.</li>
 *  <li>EMBER ARROWS: a quarter of its arrows on Easy, .35 on Normal, half on Hard fly burning, and burn what they hit
 *      by vanilla's flaming-arrow rule; they light campfires, candles and TNT as vanilla's do, nothing else.</li>
 *  <li>Steams in water or rain; attack intervals are the plain skeleton's.</li>
 *  </ul> */
public class Embered extends AbstractSkeleton {
    public Embered(EntityType<? extends Embered> type,Level level) {
        super(type,level);
        VolcanicUndeadFx.looseFeet(this);
    }

    public static AttributeSupplier.Builder createAttributes() {return AbstractSkeleton.createAttributes();}

    /** Chance that an arrow leaves the bow alight. */
    public static float igniteChance(Difficulty difficulty) {
        return switch(difficulty) {case PEACEFUL,EASY->.25F;case NORMAL->.35F;case HARD->.5F;};
    }
    public static boolean shouldIgniteArrow(Difficulty difficulty,RandomSource random) {
        return random.nextFloat()<igniteChance(difficulty);
    }
    /** How long the arrow burns, as a Flame bow's: 100 seconds (it goes out in water). */
    public static final float ARROW_FIRE_SECONDS=100F;

    @Override protected AbstractArrow getArrow(ItemStack ammo,float power,ItemStack weapon) {
        AbstractArrow arrow=super.getArrow(ammo,power,weapon);
        if(shouldIgniteArrow(level().getDifficulty(),getRandom())) arrow.igniteForSeconds(ARROW_FIRE_SECONDS);
        return arrow;
    }

    @Override public void aiStep() {
        super.aiStep();
        VolcanicUndeadFx.hissWhenWet(this);
    }

    @Override protected SoundEvent getAmbientSound() {return VolcanicUndeadContent.EMBERED_AMBIENT;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return VolcanicUndeadContent.EMBERED_HURT;}
    @Override protected SoundEvent getDeathSound() {return VolcanicUndeadContent.EMBERED_DEATH;}
    @Override protected SoundEvent getStepSound() {return VolcanicUndeadContent.EMBERED_STEP;}

    @Override public void playAmbientSound() {
        super.playAmbientSound();
        VolcanicUndeadFx.crackle(this);
    }

    @Override public void die(DamageSource source) {
        super.die(source);
        VolcanicUndeadFx.deathHiss(this);
    }
}
