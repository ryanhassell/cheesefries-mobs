package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

public final class Tapir extends BankWalker {
    public float wet,wetO,ford,fordO;
    public Tapir(EntityType<? extends Tapir> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,27).add(Attributes.MOVEMENT_SPEED,.258);
    }
    @Override protected float getSoundVolume() {return .17F;}
    @Override public int getAmbientSoundInterval() {return 512;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.TAPIR_SNUFFLE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.TAPIR_SQUEAK.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            wetO=wet;
            fordO=ford;
            wet=Mth.approach(wet,isInWater()?1:0,.14F);
            ford=Mth.approach(ford,stage()==WATER?1:0,.13F);
        }
    }
    @Override Trip journey() {return new Crossing();}
    private final class Crossing extends Trip {
        @Override boolean hours(ServerLevel level) {return alarmed();}
        @Override boolean plan(BlockPos edge,Direction direction) {
            // A shallow bed with a clear far bank leaves time to surface before the next breath.
            for(int i=1;i<=12;i++) {
                var p=edge.relative(direction,i);
                if(dry(p)) {
                    if(i<5)return false;
                    finish=p;
                    return true;
                }
                if(!clear(p)||!water(p.below())||!water(p.below(2))
                        ||!level().getBlockState(p.below(3)).isFaceSturdy(level(),p.below(3),Direction.UP))return false;
            }
            return false;
        }
        @Override public void tick() {
            age++;
            if(stage()==ENTER&&isInWater())stage(WATER);
            if(stage()==WATER&&range(finish)<2.18)stage(LEAVE);
            if(stage()==LEAVE) {
                if(isInWater()&&getY()<finish.getY()-.79)steer(finish,.073,.165);
                else {
                    land();
                    if(stage()==LAND)playSound(BigFaunaCall.TAPIR_EXHALE.event(),.21F,.97F);
                }
            } else steer(finish,.134,isInWater()?-.144:getDeltaMovement().y);
        }
    }
}
