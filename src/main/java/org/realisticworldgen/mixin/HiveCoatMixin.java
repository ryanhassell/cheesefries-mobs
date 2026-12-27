package org.realisticworldgen.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BeehiveBlockEntity.Occupant.class)
abstract class HiveCoatMixin {
    // Hives discard UUIDs. Resolve a missing decision as native after loading the
    // occupant, before addFreshEntity can roll on the replacement UUID.
    @Inject(method = "createEntity", at = @At("RETURN"))
    private void realisticWorldgen$occupant(Level level, BlockPos pos, CallbackInfoReturnable<Entity> result) {
        Entity bee = result.getReturnValue();
        if (level instanceof ServerLevel && bee != null && bee.getType() == EntityTypes.BEE) {
            ShinyCharm.preserve(bee);
        }
    }
}
