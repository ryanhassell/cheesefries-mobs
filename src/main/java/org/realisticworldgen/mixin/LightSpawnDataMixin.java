package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.realisticworldgen.fabric.fauna.VanillaWildlife;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** SpawnerData otherwise substitutes a pig for any registered MISC type. */
@Mixin(MobSpawnSettings.SpawnerData.class)
abstract class LightSpawnDataMixin {
    @WrapOperation(method="<init>",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/EntityType;getCategory()Lnet/minecraft/world/entity/MobCategory;"))
    private MobCategory realisticWorldgen$spawnEntry(EntityType<?> type,Operation<MobCategory> original) {
        MobCategory category=original.call(type);
        return category==MobCategory.MISC?VanillaWildlife.category(type):category;
    }
}
