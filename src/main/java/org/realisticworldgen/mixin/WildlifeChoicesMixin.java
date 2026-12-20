package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.realisticworldgen.fabric.fauna.VanillaWildlife;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The biome branch is shared by selection and recheck. Structure overrides return before it. */
@Mixin(ChunkGenerator.class)
abstract class WildlifeChoicesMixin {
    @WrapOperation(method="getMobsAt",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/biome/MobSpawnSettings;getMobsToSpawn(Lnet/minecraft/world/entity/MobCategory;)Lnet/minecraft/util/random/WeightedList;"))
    private WeightedList<MobSpawnSettings.SpawnerData> cheesefries$biomeChoices(MobSpawnSettings settings,MobCategory category,
            Operation<WeightedList<MobSpawnSettings.SpawnerData>> original,@Local(argsOnly=true) Level level,@Local(argsOnly=true) BlockPos pos) {
        var existing=original.call(settings,category);
        return level instanceof ServerLevel server?VanillaWildlife.choices(server,pos,category,existing,false):existing;
    }
}
