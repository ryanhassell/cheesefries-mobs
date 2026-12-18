package org.realisticworldgen.mixin;

import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The shared food web lives in World Generator. Install this edge only with the animal. */
@Mixin(value=FoodWeb.class,remap=false)
abstract class WhaleSharkDietMixin {
    @Shadow private static void hunter(String id,float mouth,String... eats) {throw new AssertionError();}
    @Shadow private static void prey(String id,float width,float worth) {throw new AssertionError();}

    @Inject(method="<clinit>",at=@At("TAIL"))
    private static void addWhaleShark(CallbackInfo ci) {
        hunter(FoodWeb.WHALE_SHARK,1.2F,FoodWeb.KRILL);
        prey(FoodWeb.WHALE_SHARK,1.8F,0);
    }
}
