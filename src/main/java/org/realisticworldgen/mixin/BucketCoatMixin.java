package org.realisticworldgen.mixin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Both the vanilla bucket path and the canary cage use these common NBT helpers. */
@Mixin(Bucketable.class)
interface BucketCoatMixin {
    // Successful pickup discards the animal before a missing holder can resolve or
    // time out. Vanilla dropLeash already handles every live holder.
    @Inject(method = "bucketMobPickup", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;discard()V"))
    private static void realisticWorldgen$returnPendingLead(Player player, InteractionHand hand, LivingEntity animal,
                                                           CallbackInfoReturnable<?> ci) {
        if (!(animal instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
        var pending = mob.getLeashData();
        if (pending == null || pending.delayedLeashInfo == null || mob.isLeashed()
                || !RealisticWorldgen.ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace())) return;
        mob.setLeashData(null);
        mob.spawnAtLocation(level, Items.LEAD);
    }

    @Inject(method = "saveDefaultDataToBucketTag", at = @At("TAIL"))
    private static void realisticWorldgen$pack(Mob mob, ItemStack stack, CallbackInfo ci) {
        ShinyCharm.saveBucket(mob, stack);
    }

    @Inject(method = "loadDefaultDataFromBucketTag", at = @At("TAIL"))
    private static void realisticWorldgen$release(Mob mob, CompoundTag tag, CallbackInfo ci) {
        ShinyCharm.loadBucket(mob, tag);
    }
}
