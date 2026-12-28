package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MobBucketItem;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MobBucketItem.class)
abstract class ClownfishBucketMixin {
    // A missing source component can be filled by a random native color during creation.
    @WrapOperation(method = "spawn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Bucketable;loadFromBucketTag(Lnet/minecraft/nbt/CompoundTag;)V"))
    private void cheesefries$restoreBar(Bucketable animal, CompoundTag tag, Operation<Void> original,
                                        @Local(argsOnly = true) ItemStack source) {
        original.call(animal, tag);
        if (animal instanceof TropicalFish fish) ShinyCharm.releaseClownfish(fish, source, tag);
    }
}
