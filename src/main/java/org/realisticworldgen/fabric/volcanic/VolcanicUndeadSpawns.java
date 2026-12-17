package org.realisticworldgen.fabric.volcanic;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.PlanetChunkGenerator;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.VolcanicGasMobs;
import org.realisticworldgen.fabric.VolcanoUnrest;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.VolcanicGas;
import org.realisticworldgen.planet.Volcanoes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleSupplier;

/** VOLCANIC-UNDERWORLD VU-S1 (design D3.3). Where the {@link Smoldered} and the {@link Embered} appear on their own.
 *
 *  <h2>The placement predicate</h2>
 *  {@link #check} replaces {@code Monster.isDarkEnoughToSpawn} for both types: the volcanic darkness ({@link #dark}: no
 *  daylight reaches the block, block light at most {@link #BLOCK_LIGHT_MAX}), and then a place, which is one of
 *  <ul><li>the ring of a surface lava lake: inside the rim crest of the crater that holds the lake, no further than
 *  {@link #RING} blocks from the lake's shore, and out of the volcanic gas at {@link VolcanicGas#DANGER} (they would choke
 *  and look broken); or</li>
 *  <li>the Volcanic Depths biome (VU-B2 writes the biome and its spawn list; the key is only named here).</li></ul>
 *  The surface ring is NIGHT ONLY because the darkness is: the sky light, darkened by the hour, must be 7 or less. The
 *  ones already there by day stay (they do not burn) but no new ones arrive.
 *
 *  <h2>Cost</h2>
 *  The biome lists carry the two types only in the {@code volcano} and {@code caldera} biomes, so the predicate is not
 *  asked elsewhere. There it is the two light reads, then a lookup in {@link Index}, a per-chunk cached list of the lava
 *  lakes that can reach the chunk: away from the lakes it is an empty list, and nothing else is computed. The gas, the
 *  dearest read, is last and only for a position the ring already admits. */
public final class VolcanicUndeadSpawns {
    private VolcanicUndeadSpawns() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** The darkened sky light a block may have, as vanilla's surface rule; the block light it may have (D3.3: lava gives 15
     *  beside it and 11 four blocks off, so the lake's glow stops spawns only within three blocks of it). */
    public static final int SKY_LIGHT_MAX=7,BLOCK_LIGHT_MAX=11;
    /** Blocks from the lava's shore that the ring reaches. */
    public static final double RING=40;
    /** The biome spawn weights of the surface biomes and the group sizes (D3.3). */
    public static final int SMOLDERED_WEIGHT=40,EMBERED_WEIGHT=30,GROUP_LEAST=1,GROUP_MOST=2;
    public static final ResourceKey<Biome> VOLCANO_BIOME=ResourceKey.create(Registries.BIOME,id("volcano"));
    public static final ResourceKey<Biome> CALDERA_BIOME=ResourceKey.create(Registries.BIOME,id("caldera"));
    /** VU-B2 writes this biome; until then no position is in it and the key matches nothing. */
    public static final ResourceKey<Biome> VOLCANIC_DEPTHS_BIOME=VolcanicDepthsBlockContent.VOLCANIC_DEPTHS_BIOME;

    // ---------------------------------------------------------------------------------------------------------------
    // Darkness (pure).

    /** The volcanic darkness from the three numbers: the raw sky light of the block, how far the hour (or a storm) darkens
     *  the sky, and the block light. No daylight reaches the block when the darkened sky light is 7 or less. */
    public static boolean dark(int rawSkyLight,int skyDarken,int blockLight) {
        return Math.max(0,rawSkyLight-skyDarken)<=SKY_LIGHT_MAX&&blockLight<=BLOCK_LIGHT_MAX;
    }
    /** The same, read from a level at a block. A storm darkens the sky by 10 as vanilla's own test does. */
    public static boolean dark(ServerLevelAccessor level,BlockPos pos) {
        int darken=Math.max(level.getSkyDarken(),level.getLevel().isThundering()?10:0);
        return dark(level.getBrightness(LightLayer.SKY,pos),darken,level.getBrightness(LightLayer.BLOCK,pos));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The ring of a lava lake (pure, on records).

    /** A surface lava lake with what the ring needs: the pool (its centre and the crest of its shore on every bearing) and
     *  the signed distance from the rim crest of the crater that holds it (negative inside, NaN where there is no rim). */
    public record LavaLake(Volcanoes.Lake pool,DoubleBinaryOperator rimGap) {
        /** The furthest from the pool's centre that the ring reaches. */
        public double reach() {
            double widest=0;
            for(float c:pool.crest()) widest=Math.max(widest,c);
            return widest+RING;
        }
        /** Whether a block column is in this lake's ring: past the lava's shore, no more than {@link #RING} blocks of
         *  bearing-radius from it, and inside the rim crest. */
        public boolean admits(double bx,double bz) {
            double dx=bx-pool.cx(),dz=bz-pool.cz();
            double shore=pool.crest(Math.atan2(dz,dx)),d=Math.hypot(dx,dz);
            if(d<shore||d>shore+RING) return false;
            double gap=rimGap.applyAsDouble(bx,bz);
            return !Double.isNaN(gap)&&gap<0;
        }
    }

    /** The lava lakes of a planet and, per chunk, the ones that can reach it. */
    public static final class Index {
        public static final Index EMPTY=new Index(List.of());
        /** The cache is dropped whole past this many chunks, so a long game cannot grow it without bound. */
        static final int CACHE_MAX=4096;
        private final List<LavaLake> all;
        private final ConcurrentHashMap<Long,List<LavaLake>> byChunk=new ConcurrentHashMap<>();
        public Index(List<LavaLake> all) {this.all=List.copyOf(all);}
        public boolean isEmpty() {return all.isEmpty();}
        /** The lakes whose ring can touch the chunk (cx, cz): an empty list away from every volcano with a lava lake. */
        public List<LavaLake> near(int cx,int cz) {
            if(all.isEmpty()) return List.of();
            long key=((long)cx<<32)^(cz&0xFFFFFFFFL);
            var held=byChunk.get(key);
            if(held!=null) return held;
            double mx=cx*16+8,mz=cz*16+8;
            var found=new ArrayList<LavaLake>();
            for(var lake:all)
                if(Math.hypot(mx-lake.pool().cx(),mz-lake.pool().cz())<=lake.reach()+12) found.add(lake);
            held=found.isEmpty()?List.of():List.copyOf(found);
            if(byChunk.size()>=CACHE_MAX) byChunk.clear();
            byChunk.put(key,held);
            return held;
        }
        /** The lava lakes of a planet: every edifice whose summit holds a lava lake (the youngest shields and strato pits). */
        public static Index of(PlanetModel model) {
            var volcanoes=model.volcanoes;
            if(!volcanoes.lakesWarm()) return EMPTY;
            var found=new ArrayList<LavaLake>();
            for(var e:volcanoes.edifices()) {
                if(e.summit()!=Volcanoes.LAVA_LAKE) continue;
                var pool=volcanoes.lavaLake(e,model::craterFreeHeight);
                if(pool!=null) found.add(new LavaLake(pool,(x,z)->volcanoes.rimGap(e,x,z)));
            }
            found.addAll(plateCalderaLakes(model));
            return found.isEmpty()?EMPTY:new Index(found);
        }
    }
    /** HOOK: the caldera lava lakes of vo/plates, not on main yet. When that branch lands this returns them as {@link LavaLake}s. */
    static List<LavaLake> plateCalderaLakes(PlanetModel model) {return List.of();}

    private static final Map<PlanetModel,Index> INDEXES=Collections.synchronizedMap(new WeakHashMap<>());
    /** The index of a level's planet, or {@link Index#EMPTY} where the level is not a planet of this mod. */
    public static Index indexOf(ServerLevelAccessor level) {
        if(!(level.getLevel().getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator)) return Index.EMPTY;
        var model=generator.model();
        var held=INDEXES.get(model);
        if(held!=null) return held;
        var built=Index.of(model);
        if(built!=Index.EMPTY||model.volcanoes.lakesWarm()) INDEXES.put(model,built);
        return built;
    }
    /** D3.3 {@code lavaLakesNear(cx,cz)}: the lava lakes that can reach a chunk of this level. */
    public static List<LavaLake> lavaLakesNear(ServerLevelAccessor level,int cx,int cz) {
        return indexOf(level).near(cx,cz);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The place (pure) and the placement predicate.

    /** Whether a dark position may take one of the two types: in the Volcanic Depths, or in the ring of one of the lakes
     *  near its chunk and out of the dangerous gas. {@code gas} is asked only for a position the ring admits. */
    public static boolean place(List<LavaLake> near,double bx,double bz,BooleanSupplier inDepths,DoubleSupplier gas) {
        for(var lake:near)
            if(lake.admits(bx,bz)) return gas.getAsDouble()<VolcanicGas.DANGER;
        return inDepths.getAsBoolean();
    }

    /** The placement predicate of both types: vanilla's monster rules with the volcanic darkness and the place in their
     *  stead. Not on peaceful; a spawner or a command (which ignore light) takes the vanilla mob rules alone. */
    public static boolean check(EntityType<? extends Mob> type,ServerLevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                RandomSource random) {
        if(level.getDifficulty()==Difficulty.PEACEFUL) return false;
        if(!EntitySpawnReason.ignoresLightRequirements(reason)) {
            if(!dark(level,pos)) return false;
            var near=lavaLakesNear(level,Math.floorDiv(pos.getX(),16),Math.floorDiv(pos.getZ(),16));
            if(!place(near,pos.getX()+.5,pos.getZ()+.5,
                    ()->level.getBiome(pos).is(VOLCANIC_DEPTHS_BIOME),
                    ()->gasAt(level,pos))) return false;
        }
        return Mob.checkMobSpawnRules(type,level,reason,pos,random);
    }
    private static double gasAt(ServerLevelAccessor level,BlockPos pos) {
        var gas=VolcanicGasMobs.gasOf(level.getLevel());
        return gas==null?0:VolcanoUnrest.concentration(level.getLevel(),gas,pos.getX(),pos.getY()+.5,pos.getZ());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Registration.

    /** Placement table entries, from {@link VolcanicUndeadContent#register} so the in-memory tests, which have no mixins,
     *  register the same way the game does. */
    public static void registerPlacements() {
        SpawnPlacements.register(VolcanicUndeadContent.SMOLDERED,SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,VolcanicUndeadSpawns::check);
        SpawnPlacements.register(VolcanicUndeadContent.EMBERED,SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,VolcanicUndeadSpawns::check);
    }
    /** The biome lists of the surface biomes. From the mod initializer (it reaches vanilla's biomes at data load). */
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(VOLCANO_BIOME,CALDERA_BIOME),MobCategory.MONSTER,
                VolcanicUndeadContent.SMOLDERED,SMOLDERED_WEIGHT,GROUP_LEAST,GROUP_MOST);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(VOLCANO_BIOME,CALDERA_BIOME),MobCategory.MONSTER,
                VolcanicUndeadContent.EMBERED,EMBERED_WEIGHT,GROUP_LEAST,GROUP_MOST);
    }
}
