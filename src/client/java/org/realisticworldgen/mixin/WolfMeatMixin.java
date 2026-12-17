package org.realisticworldgen.mixin;

import net.minecraft.client.renderer.entity.WolfRenderer;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.world.entity.animal.wolf.Wolf;
import org.realisticworldgen.client.HeldMeat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** R311, R335. THE MEAT IN A WOLF'S MOUTH: a wild wolf that picks a piece of meat up off the ground carries it in its main
 *  hand (ScavengeGoal), which vanilla's wolf never draws. This adds ONE thing at the TAIL of vanilla's own state
 *  extraction -- the held stack, on Fabric's render-state data -- and {@link HeldMeat.Layer}, added to the wolf's renderer
 *  through Fabric's layer callback, draws it in the jaws. Nothing of vanilla's is read but the main hand, and nothing is
 *  written but that one entry; a wolf holding nothing draws exactly as vanilla. Listed in docs/COMPATIBILITY.md. */
@Mixin(WolfRenderer.class)
public abstract class WolfMeatMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/animal/wolf/Wolf;Lnet/minecraft/client/renderer/entity/state/WolfRenderState;F)V",
            at=@At("TAIL"))
    private void realisticWorldgen$meatInTheMouth(Wolf wolf,WolfRenderState state,float partialTicks,CallbackInfo callback) {
        HeldMeat.extract(wolf,state);
    }
}
