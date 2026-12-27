package org.realisticworldgen.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.realisticworldgen.fabric.fauna.ShoulderCoats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ShoulderCoatsMixin {
    @Inject(method = {"setShoulderEntityLeft", "setShoulderEntityRight"}, at = @At("TAIL"), require = 2)
    private void cheesefries$perched(CompoundTag bird, CallbackInfo ci) {
        ShoulderCoats.refresh((ServerPlayer) (Object) this);
    }
}
