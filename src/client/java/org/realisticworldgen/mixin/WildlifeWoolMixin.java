package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.SheepRenderState;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.MorphTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Both fleece and shorn undercoat use this path. Keep wool dye, rainbow cycling and
 * unrelated layers (e.g. harnesses, collars and horse markings) under vanilla control. */
@Mixin(RenderLayer.class)
abstract class WildlifeWoolMixin {
    @ModifyArg(method = "renderColoredCutoutModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityCutout("
                    + "Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"), index = 0)
    private static Identifier cheesefries$fleece(Identifier skin, @Local(argsOnly = true) LivingEntityRenderState state) {
        return state instanceof SheepRenderState sheep && !sheep.isJebSheep
                && skin.getPath().startsWith("textures/entity/sheep/sheep_wool") ? MorphTextures.skin(state, skin) : skin;
    }
}
