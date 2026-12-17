package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import org.realisticworldgen.fabric.mob.LandStock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** ABUNDANCE 2.3 (AB-2a). A body the land stock put down may be taken by vanilla's far-away despawn, like a fish.
 *
 *  Vanilla asks {@code removeWhenFarAway(double)} at two places in {@code Mob.checkDespawn}: at once beyond the category's
 *  despawn distance, and at random (one in 800 a tick) beyond its no-despawn distance after 600 idle ticks. Several mod
 *  animals answer false to it (and vanilla's {@code Animal} is persistent the same way), so the rule wraps the CALL and
 *  does not override the method: a tagged body with no name, no lead, no rider and no love in it is allowed to go. A
 *  chunk-generated (untagged) animal is unchanged. Listed in docs/COMPATIBILITY.md. */
@Mixin(Mob.class)
public abstract class StockedDespawnMixin {
    @WrapOperation(method="checkDespawn",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Mob;removeWhenFarAway(D)Z"))
    private boolean realisticWorldgen$stockedMayGo(Mob self,double distanceSquared,Operation<Boolean> original) {
        return original.call(self,distanceSquared)||LandStock.mayGo(self);
    }
}
