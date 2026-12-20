package org.realisticworldgen.mixin;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.PotentialCalculator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The same per-tick limits and counters used by SpawnState.canSpawn and afterSpawn. */
@Mixin(NaturalSpawner.SpawnState.class)
public interface LightSpawnStateMixin {
    @Invoker("canSpawnForCategoryGlobal") boolean realisticWorldgen$globalRoom(MobCategory category);
    @Invoker("canSpawnForCategoryLocal") boolean realisticWorldgen$localRoom(MobCategory category,ChunkPos chunk);
    @Accessor("lastCheckedType") EntityType<?> realisticWorldgen$checkedType();
    @Accessor("lastCheckedPos") BlockPos realisticWorldgen$checkedPos();
    @Accessor("lastCharge") double realisticWorldgen$charge();
    @Accessor("spawnPotential") PotentialCalculator realisticWorldgen$potential();
    @Accessor("mobCategoryCounts") Object2IntOpenHashMap<MobCategory> realisticWorldgen$counts();
    @Accessor("localMobCapCalculator") LocalMobCapCalculator realisticWorldgen$localCaps();
}
