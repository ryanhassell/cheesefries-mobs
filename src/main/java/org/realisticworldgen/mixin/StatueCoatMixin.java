package org.realisticworldgen.mixin;

import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CopperGolemStatueBlockEntity.class)
abstract class StatueCoatMixin {
    @Inject(method = "createStatue", at = @At("HEAD"))
    private void realisticWorldgen$finish(CopperGolem golem, CallbackInfo ci) {
        ShinyCharm.saveStatue((CopperGolemStatueBlockEntity)(Object)this, golem);
    }

    @Inject(method = "removeStatue", at = @At("RETURN"))
    private void realisticWorldgen$awaken(BlockState state, CallbackInfoReturnable<CopperGolem> ci) {
        ShinyCharm.restoreStatue((CopperGolemStatueBlockEntity)(Object)this, ci.getReturnValue());
    }
}
