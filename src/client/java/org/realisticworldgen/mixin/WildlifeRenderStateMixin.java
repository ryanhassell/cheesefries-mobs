package org.realisticworldgen.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.client.MorphTextures;
import org.realisticworldgen.fabric.fauna.ShoulderCoats;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Capture during extraction, including non-living crawlers, flat sprites and colony anchors.
 * Submission must not look up a live entity or consult a player's inventory. */
@Mixin(EntityRenderer.class)
abstract class WildlifeRenderStateMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void cheesefries$captureCoat(Entity entity, EntityRenderState state, float partial, CallbackInfo ci) {
        MorphTextures.capture(state, WildlifeMorphs.skinPalette(entity));
        if (entity instanceof Player player) MorphTextures.captureShoulders(state, ShoulderCoats.mask(player));
    }
}
