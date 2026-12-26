package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import org.realisticworldgen.fabric.fauna.VanillaWildlife;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Same effective category for immediate charging as for the next tick's full recount. */
@Mixin(NaturalSpawner.SpawnState.class)
abstract class WildlifeCountMixin {
    @WrapOperation(method="afterSpawn",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/EntityType;getCategory()Lnet/minecraft/world/entity/MobCategory;"))
    private MobCategory cheesefries$afterSpawn(EntityType<?> type,Operation<MobCategory> original) {
        var category=original.call(type);
        return category==MobCategory.MISC?VanillaWildlife.category(type):category;
    }
}
