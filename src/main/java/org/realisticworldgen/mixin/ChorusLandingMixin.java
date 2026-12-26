package org.realisticworldgen.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.consume_effects.TeleportRandomlyConsumeEffect;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.fauna.OuterFauna;
import org.realisticworldgen.fabric.fauna.OuterFaunaContent.Species;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TeleportRandomlyConsumeEffect.class)
abstract class ChorusLandingMixin {
    // TELEPORT is posted at departure. At successful return the eater is at the real landing.
    @Inject(method = "apply", at = @At("RETURN"))
    private void afterChorusFruit(Level level, ItemStack stack, LivingEntity eater, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() || !(level instanceof ServerLevel server) || level.dimension() != Level.END
                || !stack.is(Items.CHORUS_FRUIT) || !(eater instanceof Player player) || player.level() != level
                || player.isSpectator() || player.isInvisible() || !player.isAlive() || player.isRemoved()) return;
        var feet = player.position();
        for (var oracle : server.getEntitiesOfClass(OuterFauna.class, AABB.ofSize(feet, 16, 16, 16),
                mob -> mob.species == Species.CHORUS_ORACLE)) oracle.noticeChorusLanding(feet);
    }
}
