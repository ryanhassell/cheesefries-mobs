package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.fauna.VanillaWildlife;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
abstract class WildlifeLeadMixin {
    // A saved lead has no live holder until tickLeash resolves it. Attaching a new lead here
    // would overwrite that record without dropping the original, allowing e.g. a canary capture.
    @WrapOperation(method="interact",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Leashable;canHaveALeashAttachedTo(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean cheesefries$keepSavedLead(Leashable subject,Entity holder,Operation<Boolean> original) {
        if(holder instanceof Player&&subject instanceof Mob mob&&mob.mayBeLeashed()&&!mob.isLeashed()
                &&VanillaWildlife.managed(mob.getType())) return false;
        return original.call(subject,holder);
    }
}
