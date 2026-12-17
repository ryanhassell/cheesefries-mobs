package org.realisticworldgen.mixin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.realisticworldgen.fabric.mob.LandStock;
import org.spongepowered.asm.mixin.Mixin;

/** ABUNDANCE 2.3 (AB-2a). A stocked body is not written into its chunk: {@code Mob.checkDespawn} removes nothing while
 *  the level has no player, so a saved body would come back with its chunk and pile up across sessions. A named or leashed
 *  stocked animal is saved like any pet.
 *
 *  {@code Mob} declares no {@code shouldBeSaved} (it is {@code Entity}'s), so this adds the override and calls
 *  {@code super}; {@code ShoalCodMixin} on {@code Cod} does the same and both compose. Listed in docs/COMPATIBILITY.md. */
@Mixin(Mob.class)
public abstract class StockedNotSavedMixin extends LivingEntity {
    protected StockedNotSavedMixin(EntityType<? extends LivingEntity> type,Level level) {super(type,level);}

    @Override public boolean shouldBeSaved() {
        return !LandStock.transientBody((Mob)(Object)this)&&super.shouldBeSaved();
    }
}
