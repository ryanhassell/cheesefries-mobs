package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.levelgen.feature.treedecorators.BeehiveDecorator;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BeehiveDecorator.class)
abstract class TreeNestCoatMixin {
    // Only the vanilla tree decorator, immediately after Occupant.create. Never hook general hive storage.
    @WrapOperation(method = "lambda$place$3", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/BeehiveBlockEntity;storeBee("
                    + "Lnet/minecraft/world/level/block/entity/BeehiveBlockEntity$Occupant;)V"))
    private static void realisticWorldgen$treeBee(BeehiveBlockEntity nest, BeehiveBlockEntity.Occupant bee,
                                                  Operation<Void> original) {
        original.call(nest, ShinyCharm.treeBee(nest, bee));
    }
}
