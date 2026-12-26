package org.realisticworldgen.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.animal.fish.Salmon;
import org.realisticworldgen.client.SalmonReddPose;
import org.realisticworldgen.fabric.AirActs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reuse Worldgen's tracking-only CUT message, independent of the silt particle budget. */
@Pseudo
@Mixin(targets="org.realisticworldgen.client.ReddThrows",remap=false)
abstract class ReddCutMixin {
    @Inject(method="heard",at=@At("HEAD"))
    private static void cheesefries$cut(AirActs.Act act,CallbackInfo ci) {
        if(act.kind()!=AirActs.CUT) return;
        var level=Minecraft.getInstance().level;
        if(level!=null&&level.getEntity(act.entity()) instanceof Salmon fish) SalmonReddPose.cut(fish);
    }
}
