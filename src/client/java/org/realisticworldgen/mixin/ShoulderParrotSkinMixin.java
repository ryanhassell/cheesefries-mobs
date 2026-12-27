package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.MorphTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ParrotOnShoulderLayer.class)
abstract class ShoulderParrotSkinMixin {
    @ModifyExpressionValue(method = "submitOnShoulder", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/ParrotRenderer;getVariantTexture("
                    + "Lnet/minecraft/world/entity/animal/parrot/Parrot$Variant;)Lnet/minecraft/resources/Identifier;"))
    private Identifier cheesefries$perchedSkin(Identifier nativeSkin, @Local(argsOnly = true) AvatarRenderState state,
                                               @Local(argsOnly = true) boolean left) {
        return MorphTextures.shoulder(state, left, nativeSkin);
    }
}
