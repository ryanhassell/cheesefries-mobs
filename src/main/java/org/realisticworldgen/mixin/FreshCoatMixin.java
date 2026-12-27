package org.realisticworldgen.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
abstract class FreshCoatMixin {
    // Before tracking, after position, UUID and any saved bucket data are available.
    // The chunk deserializer and dimension transfers do not call addFreshEntity.
    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void realisticWorldgen$coat(Entity animal, CallbackInfoReturnable<Boolean> ci) {
        ShinyCharm.onSpawn((ServerLevel)(Object)this, animal);
    }
}
