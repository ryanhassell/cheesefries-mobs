package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.PotentialCalculator;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.realisticworldgen.fabric.fauna.AntTrail;
import org.realisticworldgen.fabric.fauna.VanillaSiteSpawns;
import org.realisticworldgen.fabric.fauna.VanillaWildlife;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flat sprites and crawlers are real entities but cannot pass the vanilla Mob cast. */
@Mixin(NaturalSpawner.class)
abstract class LightSpawnMixin {
    /** Only the natural-spawn check can admit an unsummonable light type. Commands keep their own rules. */
    @WrapOperation(method="isValidSpawnPostitionForType",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/EntityType;canSummon()Z"))
    private static boolean realisticWorldgen$lightCandidate(EntityType<?> type,Operation<Boolean> original) {
        return original.call(type)||VanillaWildlife.light(type);
    }

    /** Vanilla already counted the global category and spawn potential for non-Mobs in this callback.
     * Its local count is guarded by instanceof Mob, so only these entities need a local charge. */
    @Inject(method="lambda$createState$0",at=@At("TAIL"))
    private static void realisticWorldgen$countLight(ServerLevel level,BlockPos pos,Entity entity,
            PotentialCalculator potential,LocalMobCapCalculator local,MobCategory category,
            Object2IntOpenHashMap<MobCategory> counts,LevelChunk chunk,CallbackInfo ci) {
        if(category!=MobCategory.MISC&&!(entity instanceof Mob)&&VanillaWildlife.light(entity.getType()))
            local.addMob(chunk.getPos(),category);
    }

    /** This call follows the vanilla distance, placement, collision and SpawnPredicate checks.
     * Returning null finishes this chunk's category attempt after a single lightweight placement. */
    @WrapOperation(method="spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;"
            +"Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;"
            +"Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;"
            +"Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/level/NaturalSpawner;getMobForSpawn("
                    +"Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/EntityType;)Lnet/minecraft/world/entity/Mob;"))
    private static Mob realisticWorldgen$spawnLight(ServerLevel level,EntityType<?> type,Operation<Mob> original,
            @Local BlockPos.MutableBlockPos sampled,@Local(argsOnly=true) MobCategory category,
            @Local(argsOnly=true) ChunkAccess chunk,@Local(argsOnly=true) NaturalSpawner.SpawnPredicate predicate) {
        if(!VanillaWildlife.light(type))return original.call(level,type);
        var state=(LightSpawnStateMixin)level.getChunkSource().getLastSpawnState();
        // The debug overload takes an unconditional predicate. Require the live state's exact
        // mutable cursor from this invocation, not a previous check at the same coordinates.
        if(state==null||state.realisticWorldgen$checkedType()!=type||state.realisticWorldgen$checkedPos()!=sampled
                ||category==MobCategory.MISC||category!=VanillaWildlife.category(type)
                ||!state.realisticWorldgen$globalRoom(category))return null;

        var body=type.create(level,EntitySpawnReason.NATURAL);
        if(body==null)return null;
        if(body instanceof AntTrail trail) {
            if(!VanillaSiteSpawns.prepareTrail(trail,level,sampled))return null;
        } else body.snapTo(sampled,level.getRandom().nextFloat()*360,0);

        var pos=body.blockPosition();
        var destination=ChunkPos.containing(pos);
        if(!realisticWorldgen$lightInRange(level,body,category)||!state.realisticWorldgen$localRoom(category,destination)
                ||!level.getWorldBorder().isWithinBounds(body.getBoundingBox())
                ||!level.noCollision(body.getBoundingBox())||!level.isUnobstructed(body))return null;
        // The ant strip lies beside the mound. Recheck its actual spawn cost there.
        if(!pos.equals(sampled)&&!predicate.test(type,level,pos,chunk))return null;
        double charge=state.realisticWorldgen$charge();
        if(level.addFreshEntity(body)&&!body.isRemoved()) {
            VanillaWildlife.markNaturalLight(body);
            state.realisticWorldgen$potential().addCharge(pos,charge);
            state.realisticWorldgen$counts().addTo(category,1);
            state.realisticWorldgen$localCaps().addMob(destination,category);
        }
        return null;
    }

    /** Registered MISC types allow distant spawns. Enforce the effective category's distance
     * here because these entities never reach vanilla's second, Mob-only distance check. */
    @Unique
    private static boolean realisticWorldgen$lightInRange(ServerLevel level,Entity body,MobCategory category) {
        var player=level.getNearestPlayer(body.getX(),body.getY(),body.getZ(),-1,false);
        if(player==null)return false;
        if(!VanillaWildlife.lightInRange(body,category,player.distanceToSqr(body)))return false;
        var spawn=level.getRespawnData();
        return (spawn.dimension()!=level.dimension()||!spawn.pos().closerToCenterThan(body.position(),24))
                &&level.canSpawnEntitiesInChunk(ChunkPos.containing(body.blockPosition()));
    }
}
