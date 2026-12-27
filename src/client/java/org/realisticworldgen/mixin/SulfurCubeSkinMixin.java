package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.layers.SulfurCubeInnerLayer;
import net.minecraft.client.renderer.entity.state.SulfurCubeRenderState;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.MorphTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Only the translucent animal core. A carried block or skull keeps its own render path. */
@Mixin(SulfurCubeInnerLayer.class)
abstract class SulfurCubeSkinMixin {
    @ModifyArg(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "ILnet/minecraft/client/renderer/entity/state/SulfurCubeRenderState;FF)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityTranslucent("
                    + "Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"), index = 0)
    private Identifier cheesefries$core(Identifier skin, @Local(argsOnly = true) SulfurCubeRenderState state) {
        return MorphTextures.skin(state, skin);
    }
}
