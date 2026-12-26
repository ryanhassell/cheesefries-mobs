package org.realisticworldgen.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.SalmonRenderer;
import net.minecraft.client.renderer.entity.state.SalmonRenderState;
import net.minecraft.world.entity.animal.fish.Salmon;
import org.realisticworldgen.client.SalmonReddPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SalmonRenderer.class)
abstract class SalmonReddPoseMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/animal/fish/Salmon;Lnet/minecraft/client/renderer/entity/state/SalmonRenderState;F)V",
            at=@At("TAIL"))
    private void cheesefries$sampleCut(Salmon fish,SalmonRenderState state,float partial,CallbackInfo ci) {
        SalmonReddPose.extract(fish,state,partial);
    }

    @Inject(method="setupRotations(Lnet/minecraft/client/renderer/entity/state/SalmonRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at=@At("TAIL"))
    private void cheesefries$beatGravel(SalmonRenderState state,PoseStack pose,float yaw,float scale,CallbackInfo ci) {
        SalmonReddPose.rotate(state,pose);
    }
}
