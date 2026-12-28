package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.realisticworldgen.fabric.BrownBear;
import org.realisticworldgen.fabric.SavannaLife;
import org.realisticworldgen.fabric.fauna.GiantAnteater;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.realisticworldgen.fabric.fauna.VanillaWildlife;
import org.realisticworldgen.fabric.mob.WaterSpawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NaturalSpawner.class)
abstract class WildlifeSpawnerMixin {
    // MISC builders allow distant placement. Use the usual radius for ambient and aquatic wildlife.
    @WrapOperation(method="isValidSpawnPostitionForType",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/EntityType;canSpawnFarFromPlayer()Z"))
    private static boolean cheesefries$distance(EntityType<?> type,Operation<Boolean> original) {
        if(type.getCategory()==MobCategory.MISC&&VanillaWildlife.managed(type))
            return VanillaWildlife.category(type)==MobCategory.CREATURE;
        return original.call(type);
    }

    // The optional stocking pass has its own ceilings. A naturally selected
    // individual of the same type still belongs to the normal category.
    @WrapOperation(method="createState",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/EntityType;getCategory()Lnet/minecraft/world/entity/MobCategory;"))
    private static MobCategory cheesefries$countWildlife(EntityType<?> type,Operation<MobCategory> original,
                                                         @Local Entity body,@Local(argsOnly=true) ServerLevel level) {
        var category=original.call(type);
        return category==MobCategory.MISC&&VanillaWildlife.managed(type)
                ?VanillaWildlife.recount(body,VanillaWildlife.custom(level)):category;
    }

    @WrapOperation(method={"isValidSpawnPostitionForType","isValidPositionForMob"},at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/EntityType;getCategory()Lnet/minecraft/world/entity/MobCategory;"))
    private static MobCategory cheesefries$naturalCategory(EntityType<?> type,Operation<MobCategory> original) {
        var category=original.call(type);
        return category==MobCategory.MISC?VanillaWildlife.category(type):category;
    }

    @WrapOperation(method="spawnMobsForChunkGeneration",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/biome/MobSpawnSettings;getMobsToSpawn(Lnet/minecraft/world/entity/MobCategory;)Lnet/minecraft/util/random/WeightedList;"))
    private static WeightedList<MobSpawnSettings.SpawnerData> cheesefries$generationChoices(MobSpawnSettings settings,MobCategory category,
            Operation<WeightedList<MobSpawnSettings.SpawnerData>> original,@Local(argsOnly=true) ServerLevelAccessor level,
            @Local(argsOnly=true) BlockPos pos) {
        return VanillaWildlife.choices(level,pos,category,original.call(settings,category),true);
    }

    @WrapOperation(method={"isValidSpawnPostitionForType","spawnMobsForChunkGeneration"},at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/SpawnPlacements;checkSpawnRules(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)Z"))
    private static boolean cheesefries$habitat(EntityType<?> type,ServerLevelAccessor level,EntitySpawnReason reason,
            BlockPos pos,RandomSource random,Operation<Boolean> original) {
        return VanillaWildlife.rules(type,level,reason,pos,random,()->original.call(type,level,reason,pos,random));
    }

    @WrapOperation(method="spawnMobsForChunkGeneration",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/ServerLevelAccessor;addFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)V"))
    private static void cheesefries$generatedCoat(ServerLevelAccessor level,Entity animal,Operation<Void> original) {
        ShinyCharm.insertGenerated(level,animal,()->original.call(level,animal));
    }

    @WrapOperation(method="spawnMobsForChunkGeneration",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Mob;checkSpawnObstruction(Lnet/minecraft/world/level/LevelReader;)Z"))
    private static boolean cheesefries$bearFamily(Mob mob,LevelReader level,Operation<Boolean> original,
                                                  @Local SpawnGroupData group,@Local(ordinal=2) int count) {
        // The first two ints are the chunk's minimum X and Z. The third is the sampled pack size.
        return original.call(mob,level)&&(!(mob instanceof BrownBear bear)||bear.prepareGeneratedFamily(group,count));
    }

    @WrapOperation(method="isValidPositionForMob",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/Mob;checkSpawnObstruction(Lnet/minecraft/world/level/LevelReader;)Z"))
    private static boolean cheesefries$waterFit(Mob mob,LevelReader level,Operation<Boolean> original) {
        if(original.call(mob,level))return true;
        return VanillaWildlife.water(mob.getType())&&level instanceof ServerLevel&&WaterSpawn.fits(mob,level);
    }

    // Roll the pup before vanilla checks each position. Generation still places solitary adults.
    @WrapOperation(method="spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;"
            +"Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;"
            +"Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;"
            +"Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/biome/MobSpawnSettings$SpawnerData;count()Lnet/minecraft/util/valueproviders/IntProvider;"))
    private static IntProvider cheesefries$anteaterGroup(MobSpawnSettings.SpawnerData row,Operation<IntProvider> original) {
        var count=original.call(row);
        return row.type()==SavannaLife.GIANT_ANTEATER&&count.minInclusive()==1&&count.maxInclusive()==1
                ?GiantAnteater.NATURAL_GROUP:count;
    }

    @WrapOperation(method="spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;"
            +"Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;"
            +"Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;"
            +"Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ServerLevel;addFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)V"))
    private static void cheesefries$prepareSite(ServerLevel level,Entity entity,Operation<Void> original) {
        if(entity instanceof Mob mob)VanillaWildlife.prepare(mob,level);
        if(entity instanceof TropicalFish fish)ShinyCharm.naturalClownfish(fish);
        original.call(level,entity);
    }
}
