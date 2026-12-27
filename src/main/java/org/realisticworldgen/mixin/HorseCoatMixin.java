package org.realisticworldgen.mixin;

import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkeletonHorse.class)
abstract class HorseCoatMixin {
    @Inject(method = "aiStep", at = @At("TAIL"))
    private void realisticWorldgen$afterRiders(CallbackInfo ci) {
        ShinyCharm.updateHorse((SkeletonHorse)(Object)this);
    }
}
