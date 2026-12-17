package org.realisticworldgen.fabric.volcanic;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LevelEvent;

/** The Smoldered (VOLCANIC-UNDERWORLD D3.1): a zombie that lives in the heat under the volcanoes, on the Husk's pattern.
 *
 *  <ul>
 *  <li>FIRE-PROOF: its type is built with {@code fireImmune()}, so lava and fire do it no harm and it is never drawn
 *      burning; it does not burn in daylight ({@link #isSunSensitive()} is false, as the Husk's).</li>
 *  <li>EMBER TOUCH: a hit sets its victim alight for {@link #igniteSeconds(Difficulty)} seconds. It never sets a block alight.</li>
 *  <li>QUENCHING: the Husk's water conversion turned round. Held under water for vanilla's conversion time it becomes a
 *      plain zombie, with a hiss; wet in rain it steams (client). It keeps out of water (path cost) and out of lava
 *      unless chasing.</li>
 *  </ul>
 *  Attributes, babies, reinforcements and equipment are vanilla's. NOT nether: no soul, no blaze, no wither. */
public class Smoldered extends Zombie {
    public Smoldered(EntityType<? extends Smoldered> type,Level level) {
        super(type,level);
        VolcanicUndeadFx.looseFeet(this);
    }

    public static AttributeSupplier.Builder createAttributes() {return Zombie.createAttributes();}

    /** Seconds a victim burns after a hit: 2 on Easy (and Peaceful, where it does not fight), 3 Normal, 4 Hard. */
    public static int igniteSeconds(Difficulty difficulty) {
        return switch(difficulty) {case PEACEFUL,EASY->2;case NORMAL->3;case HARD->4;};
    }

    @Override protected boolean isSunSensitive() {return false;}

    @Override public boolean doHurtTarget(ServerLevel level,Entity target) {
        boolean hit=super.doHurtTarget(level,target);
        if(hit&&target instanceof LivingEntity victim&&!victim.fireImmune())
            victim.igniteForSeconds(igniteSeconds(level.getDifficulty()));
        return hit;
    }

    // ---------------------------------------------------------------- quenching

    @Override protected boolean convertsInWater() {return true;}
    @Override protected EntityType<? extends Zombie> convertsToWhenDrowning() {return EntityTypes.ZOMBIE;}
    /** The level event vanilla plays on a conversion (the Husk's is 1041): here the hiss of fire put out. */
    @Override protected int getConversionSound() {return LevelEvent.SOUND_EXTINGUISH_FIRE;}

    @Override public void aiStep() {
        super.aiStep();
        VolcanicUndeadFx.hissWhenWet(this);
    }

    // ---------------------------------------------------------------- voices

    @Override protected SoundEvent getAmbientSound() {return VolcanicUndeadContent.SMOLDERED_AMBIENT;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return VolcanicUndeadContent.SMOLDERED_HURT;}
    @Override protected SoundEvent getDeathSound() {return VolcanicUndeadContent.SMOLDERED_DEATH;}
    @Override protected SoundEvent getStepSound() {return VolcanicUndeadContent.SMOLDERED_STEP;}

    @Override public void playAmbientSound() {
        super.playAmbientSound();
        VolcanicUndeadFx.crackle(this);
    }

    @Override public void die(DamageSource source) {
        super.die(source);
        VolcanicUndeadFx.deathHiss(this);
    }
}
