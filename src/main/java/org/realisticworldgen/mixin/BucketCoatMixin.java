package org.realisticworldgen.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Both the vanilla bucket path and the canary cage use these common NBT helpers. */
@Mixin(Bucketable.class)
interface BucketCoatMixin {
    @Inject(method = "saveDefaultDataToBucketTag", at = @At("TAIL"))
    private static void realisticWorldgen$pack(Mob mob, ItemStack stack, CallbackInfo ci) {
        ShinyCharm.saveBucket(mob, stack);
    }

    @Inject(method = "loadDefaultDataFromBucketTag", at = @At("TAIL"))
    private static void realisticWorldgen$release(Mob mob, CompoundTag tag, CallbackInfo ci) {
        ShinyCharm.loadBucket(mob, tag);
    }
}
