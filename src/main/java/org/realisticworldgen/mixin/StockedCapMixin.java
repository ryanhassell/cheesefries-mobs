package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.NaturalSpawner;
import org.realisticworldgen.fabric.SpawnRates;
import org.realisticworldgen.fabric.mob.LandStock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** ABUNDANCE 2.3 (AB-2a). Stocked animals take no place in vanilla's mob caps. {@code NaturalSpawner.createState} skips a
 *  mob whose {@code isPersistenceRequired()} or {@code requiresCustomPersistence()} is true when it counts a category, so
 *  this wraps the second call: vanilla's answer, or the body is tagged. A stocked CREATURE then never uses up the cap that
 *  cows and sheep fill. Listed in docs/COMPATIBILITY.md. */
@Mixin(NaturalSpawner.class)
public abstract class StockedCapMixin {
    @WrapOperation(method="createState",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Mob;requiresCustomPersistence()Z"))
    private static boolean realisticWorldgen$stockedNotCounted(Mob mob,Operation<Boolean> original) {
        return LandStock.skipsCap(original.call(mob),SpawnRates.custom()&&LandStock.stocked(mob));
    }
}
