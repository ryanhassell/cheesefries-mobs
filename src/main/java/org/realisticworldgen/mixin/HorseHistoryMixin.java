package org.realisticworldgen.mixin;

import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.level.storage.ValueInput;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Both types declare this reader. Mark restores even when the tag predates field coats. */
@Mixin({Horse.class, TraderLlama.class})
abstract class HorseHistoryMixin implements ShinyCharm.HorseHistory {
    @Unique private boolean cheesefries$readHorseData;

    @Inject(method = "readAdditionalSaveData", at = @At("HEAD"))
    private void cheesefries$rememberHorseLoad(ValueInput input, CallbackInfo ci) {
        cheesefries$readHorseData = true;
    }

    @Override public boolean cheesefries$restoredHorse() {
        return cheesefries$readHorseData;
    }
}
