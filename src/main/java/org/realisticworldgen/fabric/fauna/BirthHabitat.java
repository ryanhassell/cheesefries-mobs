package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.realisticworldgen.fabric.Crab;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.Squirrel;
import org.realisticworldgen.planet.Coasts;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.season.SeasonHemisphere;

/** A local bias at first insertion. A saved coat never depends on the animal's current position. */
final class BirthHabitat {
    private static final Identifier FYNBOS = Identifier.fromNamespaceAndPath("realistic_worldgen", "fynbos");
    private static final Identifier HEATHER_MOOR = Identifier.fromNamespaceAndPath("realistic_worldgen", "heather_moor");
    private static final Identifier RAINBOW_MOUNTAINS = Identifier.fromNamespaceAndPath("realistic_worldgen", "rainbow_mountains");
    private static final Identifier PAHOEHOE = Identifier.fromNamespaceAndPath("realistic_worldgen", "pahoehoe_basalt");
    private static final Identifier LAVA_TUBES = Identifier.fromNamespaceAndPath("realistic_worldgen", "lava_tubes");
    private static final Identifier VOLCANIC_DEPTHS = Identifier.fromNamespaceAndPath("realistic_worldgen", "volcanic_depths");
    private BirthHabitat() {}

    // Extra percentage points come only from the ordinary base slot. The rare draw ran first.
    // WARM and PALE are historical wire slots, not a rule about how a species is colored.
    enum Bias {
        NONE(0, 0), OPEN_SAVANNA(12, 2), MIXED_SAVANNA(7, 8), WOODLAND(2, 13),
        SPRUCE(13, 0), RED_SOIL(14, 0), GRAY_SOIL(0, 14),
        LAVA_FIELD(12, 0), DESERT_RANGE(8, 0),
        COOL_HEDGE(8, 0), WARM_HEDGE(0, 8), DRY_PUNA(6, 0);

        private final int first, second;
        Bias(int first, int second) {
            this.first = first;
            this.second = second;
        }

        byte ordinary(UUID id) {
            int roll = Integer.remainderUnsigned(id.hashCode(), 100);
            if (roll < first) return 1;
            if (roll < first + second) return 2;
            return ExtraCoats.ordinary(id);
        }
    }

    // No biome manager fallback or loading neighboring chunks. During world generation
    // the caller supplies the same center chunk the generated mob will be saved into.
    private static ChunkAccess local(ServerLevel level, ChunkAccess generated, BlockPos pos) {
        if (generated != null) return generated;
        if (level == null || level.dimension() != Level.OVERWORLD) return null;
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static Holder<Biome> biome(ChunkAccess chunk, BlockPos p) {
        return chunk.getBiome(p.getX(), p.getY(), p.getZ());
    }

    // Use the birth column, including snow layers at paw height and snow at altitude.
    // No loaded chunk means we keep the ordinary, winter-favoured base distribution.
    static boolean snowy(ServerLevel level, ChunkAccess generated, BlockPos pos, int seaLevel) {
        var chunk = local(level, generated, pos);
        return chunk == null || chunk.getBlockState(pos).is(BlockTags.SNOW)
                || chunk.getBlockState(pos.below()).is(BlockTags.SNOW)
                || biome(chunk, pos).value().getPrecipitationAt(pos, seaLevel) == Biome.Precipitation.SNOW;
    }

    // A rock-pool margin is a small, local proxy: exposed shore rock touching open
    // water within the crab's strand height band. Never follow water across a seam.
    static boolean rockPool(ServerLevel level, ChunkAccess generated, BlockPos pos, int seaLevel) {
        if (pos.getY() > seaLevel + Crab.ABOVE_SEA || pos.getY() < seaLevel - Crab.BELOW_SEA) return false;
        var chunk = local(level, generated, pos);
        if (chunk == null || !chunk.getPos().contains(pos)) return false;
        var ground = pos.below();
        if (!shoreRock(chunk.getBlockState(ground)) || !chunk.getBlockState(pos).isAir()) return false;
        for (var side : Direction.Plane.HORIZONTAL) {
            var edge = ground.relative(side);
            if (chunk.getPos().contains(edge) && chunk.getBlockState(edge).is(Blocks.WATER)
                    && chunk.getBlockState(edge.above()).isAir()) return true;
        }
        return false;
    }

    static boolean shoreRock(BlockState state) {
        return state.is(Blocks.STONE) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.ANDESITE)
                || state.is(Blocks.BASALT) || state.is(Blocks.CALCITE);
    }

    static boolean fynbos(ServerLevel level, ChunkAccess generated, BlockPos pos) {
        var chunk = local(level, generated, pos);
        if (chunk == null) return false;
        return biome(chunk, pos).unwrapKey().map(key -> FYNBOS.equals(key.identifier())).orElse(false);
    }

    static Bias sample(Entity animal, ServerLevel level, ChunkAccess generated) {
        var pos = animal.blockPosition();
        var chunk = local(level, generated, pos);
        if (chunk == null) return Bias.NONE;
        if (animal instanceof HornedLizard || animal instanceof Sidewinder)
            return soil(chunk.getBlockState(pos.below()));
        if (animal instanceof Pika)
            return pika(chunk.getBlockState(pos.below()));
        if (animal instanceof Opossum) {
            // The same read-only generator model used by hedgeColumn, even during
            // generation. No block or biome requests against the live level.
            var planet = MobSpawns.planet(animal.level());
            if (planet != null) return opossum(MobSpawns.thermal(planet, pos.getX(), pos.getZ()));
            return biome(chunk, pos).unwrapKey().map(BirthHabitat::opossum).orElse(Bias.NONE);
        }
        var habitat = biome(chunk, pos);
        if (animal instanceof Vicuna)
            return habitat.unwrapKey().map(BirthHabitat::vicuna).orElse(Bias.NONE);
        if (animal instanceof Bighorn)
            return habitat.unwrapKey().map(BirthHabitat::bighorn).orElse(Bias.NONE);
        if (animal instanceof Squirrel) {
            return habitat.is(Biomes.TAIGA) || habitat.is(Biomes.OLD_GROWTH_SPRUCE_TAIGA)
                    || habitat.is(Biomes.SNOWY_TAIGA) || habitat.is(Biomes.GROVE) ? Bias.SPRUCE : Bias.NONE;
        }
        if (animal instanceof WildDog) {
            if (habitat.is(BiomeTags.IS_FOREST) || habitat.is(BiomeTags.IS_TAIGA)
                    || habitat.is(Biomes.WOODED_BADLANDS)) return Bias.WOODLAND;
            if (habitat.is(Biomes.SAVANNA) || habitat.is(Biomes.SAVANNA_PLATEAU)
                    || habitat.is(Biomes.WINDSWEPT_SAVANNA)) {
                return dogCover(pos, true, probe -> chunk.getBlockState(probe).is(BlockTags.LEAVES));
            }
            if (canopy(chunk, pos)) return Bias.WOODLAND;
        }
        return Bias.NONE;
    }

    // A modest southern range for plains zebras. Grid latitude is in quarter turns
    // and the compass sign on a cube is the reverse of the two flat layouts.
    static boolean southernZebraRange(PlanetConfig config, double latitude) {
        return config.latitude() && Math.abs(latitude) >= 15.0 / 90.0
                && SeasonHemisphere.compassSide(config.topology(), latitude) == SeasonHemisphere.Side.SOUTH;
    }

    static boolean southernSavanna(PlanetModel planet, BlockPos pos) {
        if (planet == null) return false;
        int x = pos.getX(), z = pos.getZ();
        // Zebra and wildebeest share this stock rule. Read only the generator model, even in proto chunks.
        return southernZebraRange(planet.config, planet.grid.latitude(planet.grid.cellAt(x, z)))
                && MobSpawns.hotSavannaColumn(planet, x, z);
    }

    // Southern African blue wildebeest commonly have black beards. Move four
    // native buckets, preserving both older coat draws and the reserved residues.
    static boolean wildebeestCandidate(UUID id) {
        return Integer.remainderUnsigned(id.hashCode(), 100) < 4 && ShinyCharm.standardFieldCandidate(id);
    }

    static boolean blackBeard(Wildebeest animal, PlanetModel planet) {
        return animal.claimFreshCoat() && wildebeestCandidate(animal.getUUID())
                && animal.level().dimension() == Level.OVERWORLD && !WildCompanions.bonded(animal)
                && southernSavanna(planet, animal.blockPosition());
    }

    // Approximate the Southern ostrich's arid savannas within the existing flock range.
    static boolean ostrichRange(PlanetConfig config, double latitude) {
        return config.latitude() && Math.abs(latitude) >= 18.0 / 90 && Math.abs(latitude) <= 35.0 / 90
                && SeasonHemisphere.compassSide(config.topology(), latitude) == SeasonHemisphere.Side.SOUTH;
    }

    static boolean southernThorn(PlanetModel planet, BlockPos pos) {
        if (planet == null) return false;
        int x = pos.getX(), z = pos.getZ();
        // The drier of the two zones allowed by MobSpawns.hotSavannaColumn.
        return ostrichRange(planet.config, planet.grid.latitude(planet.grid.cellAt(x, z)))
                && MobSpawns.grazedGrasslandColumn(planet, x, z)
                && planet.ecoregions().at(x, z, planet.column(x, z)).zone() == Ecoregions.Zone.HOT_THORN;
    }

    static boolean ostrichCandidate(UUID id) {
        return Integer.remainderUnsigned(id.hashCode(), 100) < 3 && ShinyCharm.standardFieldCandidate(id);
    }

    static boolean southernOstrich(Ostrich bird, PlanetModel planet) {
        return bird.claimFlockCoat() && ostrichCandidate(bird.getUUID())
                && bird.level().dimension() == Level.OVERWORLD && !WildCompanions.bonded(bird)
                && southernThorn(planet, bird.blockPosition());
    }

    // Approximate the Mexican tableland around the type locality. The normal bird
    // spawners already select wren country. Use the same ground test for both.
    static boolean wrenRange(PlanetConfig config, double latitude) {
        return config.latitude() && Math.abs(latitude) >= 18.0 / 90 && Math.abs(latitude) <= 23.0 / 90
                && SeasonHemisphere.compassSide(config.topology(), latitude) == SeasonHemisphere.Side.NORTH;
    }

    static boolean wrenUpland(PlanetModel planet, BlockPos pos) {
        if (planet == null) return false;
        int x = pos.getX(), z = pos.getZ(), floor = planet.config.seaLevel() + 48;
        // Exclude both low ledges in a high column and towers built over low ground.
        return pos.getY() >= floor && wrenRange(planet.config, planet.grid.latitude(planet.grid.cellAt(x, z)))
                && planet.column(x, z).height() >= floor;
    }

    static boolean wrenCandidate(UUID id) {
        return Integer.remainderUnsigned(id.hashCode(), 100) < 3 && ShinyCharm.standardFieldCandidate(id);
    }

    // Approximate the Gulf coast from Hernando to Wakulla. Blue stripes can occur elsewhere.
    static boolean garterRange(PlanetConfig config, double latitude) {
        return config.latitude() && Math.abs(latitude) >= 28.0 / 90 && Math.abs(latitude) <= 31.0 / 90
                && SeasonHemisphere.compassSide(config.topology(), latitude) == SeasonHemisphere.Side.NORTH;
    }

    static boolean garterBank(PlanetModel planet, BlockPos pos) {
        if (planet == null) return false;
        int x = pos.getX(), z = pos.getZ(), cell = planet.grid.cellAt(x, z);
        if (!garterRange(planet.config, planet.grid.latitude(cell)) || planet.coasts.kind(cell) == Coasts.Kind.NONE)
            return false;
        // Stay near natural ground. Use the snake's own freshwater model without reading live chunks.
        var bank = planet.column(x, z);
        int sea = planet.config.seaLevel();
        return MobSpawns.dryLand(bank, sea) && Math.abs(pos.getY() - bank.top(sea) - 1) <= 1
                && MobSpawns.thermal(planet, x, z) > MobSpawns.WARM_BAND && MobSpawns.snakePondColumn(planet, x, z);
    }

    static boolean garterCandidate(UUID id) {
        return Integer.remainderUnsigned(id.hashCode(), 100) < 3 && ShinyCharm.standardFieldCandidate(id);
    }

    // Approximate the southern Sahara with warm, dry badlands at Ennedi and Hoggar latitudes.
    static boolean doveRange(PlanetConfig config, double latitude) {
        return config.latitude() && Math.abs(latitude) >= 16.0 / 90 && Math.abs(latitude) <= 23.0 / 90
                && SeasonHemisphere.compassSide(config.topology(), latitude) == SeasonHemisphere.Side.NORTH;
    }

    static boolean doveClimate(double thermal, double wetness) {
        return thermal > MobSpawns.WARM_BAND && wetness <= Ecoregions.positionEdge(1);
    }

    static boolean doveBadlands(PlanetModel planet, BlockPos pos, ResourceKey<Biome> habitat) {
        if (planet == null || habitat != Biomes.BADLANDS && habitat != Biomes.ERODED_BADLANDS) return false;
        int x = pos.getX(), z = pos.getZ(), sea = planet.config.seaLevel();
        if (!doveRange(planet.config, planet.grid.latitude(planet.grid.cellAt(x, z)))) return false;
        var ground = planet.column(x, z);
        return MobSpawns.dryLand(ground, sea) && Math.abs(pos.getY() - ground.top(sea) - 1) <= 1
                && doveClimate(MobSpawns.thermal(planet, x, z), MobSpawns.wetness(planet, x, z));
    }

    static boolean doveBadlands(ServerLevel level, BlockPos pos) {
        var planet = MobSpawns.planet(level);
        return planet != null && doveBadlands(planet, pos, birthBiome(level, null, pos));
    }

    // The first two white-rump buckets can keep the original gray rump instead.
    static boolean doveCandidate(UUID id) {
        int slot = Integer.remainderUnsigned(id.hashCode(), 100);
        return slot >= 70 && slot < 72 && ShinyCharm.standardFieldCandidate(id);
    }

    // Approximate Yucatán woodland by latitude within the spider monkey's existing jungle range.
    static boolean yucatanRange(PlanetConfig config, double latitude) {
        return config.latitude() && Math.abs(latitude) >= 16.0 / 90 && Math.abs(latitude) <= 22.0 / 90
                && SeasonHemisphere.compassSide(config.topology(), latitude) == SeasonHemisphere.Side.NORTH;
    }

    static boolean yucatanCandidate(UUID id) {
        return Integer.remainderUnsigned(id.hashCode(), 100) < 3 && ShinyCharm.standardFieldCandidate(id);
    }

    static boolean yucatan(SpiderMonkey monkey, PlanetModel planet) {
        if (!monkey.claimFreshCoat() || planet == null || !yucatanCandidate(monkey.getUUID())
                || monkey.level().dimension() != Level.OVERWORLD || WildCompanions.bonded(monkey)) return false;
        var pos = monkey.blockPosition();
        int x = pos.getX(), z = pos.getZ();
        return yucatanRange(planet.config, planet.grid.latitude(planet.grid.cellAt(x, z)))
                && SpiderMonkeyContent.range(planet, x, z);
    }

    // A shared latitude band for peninsular Florida. Each species also needs its own habitat.
    static boolean floridaRange(PlanetConfig config, double latitude) {
        return config.latitude() && Math.abs(latitude) >= 25.0 / 90 && Math.abs(latitude) <= 30.0 / 90
                && SeasonHemisphere.compassSide(config.topology(), latitude) == SeasonHemisphere.Side.NORTH;
    }

    private static ResourceKey<Biome> birthBiome(ServerLevelAccessor world, ChunkAccess generated, BlockPos pos) {
        var chunk = local(world instanceof ServerLevel level ? level : null, generated, pos);
        if (chunk == null || !chunk.getPos().contains(pos) || !chunk.getPersistedStatus().isOrAfter(ChunkStatus.BIOMES)) return null;
        return biome(chunk, pos).unwrapKey().orElse(null);
    }

    // Washington woodrats with cinnamon backs occur across the Columbia Plateau.
    // Use northern volcanic caves as a loose geographic proxy for the lava beds.
    static boolean woodratHabitat(PlanetConfig config, double latitude, ResourceKey<Biome> habitat) {
        return config.latitude() && Math.abs(latitude) >= 45.0 / 90 && Math.abs(latitude) <= 49.0 / 90
                && SeasonHemisphere.compassSide(config.topology(), latitude) == SeasonHemisphere.Side.NORTH
                && habitat != null && (LAVA_TUBES.equals(habitat.identifier()) || VOLCANIC_DEPTHS.equals(habitat.identifier()));
    }

    // Keep the native three-way draw. One UUID bucket in 32 of each other coat can take Cinnamon.
    static boolean cinnamonCandidate(UUID id, CaveWoodratVariant coat) {
        return (id.hashCode() & 31) == 0 && (coat == CaveWoodratVariant.BUFF_GREY || coat == CaveWoodratVariant.BASALT);
    }

    static boolean cinnamonWoodrat(ServerLevel level, CaveWoodrat rat) {
        if (!cinnamonCandidate(rat.getUUID(), rat.variant()) || level.dimension() != Level.OVERWORLD
                || rat.hasCustomName() || rat.mayBeLeashed() || rat.isVehicle() || rat.isPassenger()
                || rat.isNoAi() || rat.carrying() || SmallFaunaStock.persistent(rat) || WildCompanions.bonded(rat)) return false;
        var planet = MobSpawns.planet(level);
        if (planet == null || !planet.config.latitude()) return false;
        var pos = rat.blockPosition();
        double latitude = planet.grid.latitude(planet.grid.cellAt(pos.getX(), pos.getZ()));
        return woodratHabitat(planet.config, latitude, birthBiome(level, null, pos));
    }

    // Coppernose bluegill can have pale fin edges. Favor that existing marking
    // in warm freshwater within the normal pond range, without changing spawns.
    static boolean warmBluegillWater(double thermal) {
        return thermal > MobSpawns.WARM_BAND && MobSpawns.Pond.BLUEGILL.holds(thermal);
    }

    static boolean coppernosePond(PlanetModel planet, BlockPos pos, ResourceKey<Biome> habitat) {
        if (planet == null || habitat != Biomes.RIVER && habitat != Biomes.SWAMP) return false;
        int x = pos.getX(), z = pos.getZ();
        if (!floridaRange(planet.config, planet.grid.latitude(planet.grid.cellAt(x, z)))) return false;
        return warmBluegillWater(MobSpawns.thermal(planet, x, z)) && MobSpawns.pondColumn(planet, x, z);
    }

    static boolean coppernosePond(Bluegill fish, ServerLevelAccessor world, ChunkAccess generated) {
        if (fish.level().dimension() != Level.OVERWORLD || WildCompanions.bonded(fish)) return false;
        var planet = MobSpawns.planet(world);
        if (planet == null) return false;
        var pos = fish.blockPosition();
        return coppernosePond(planet, pos, birthBiome(world, generated, pos));
    }

    // Florida Burrowing Owls have whiter spotting on warm, open prairie.
    static boolean owlPrairie(PlanetModel planet, BlockPos pos, ResourceKey<Biome> habitat) {
        if (planet == null || habitat != Biomes.PLAINS) return false;
        int x = pos.getX(), z = pos.getZ();
        return floridaRange(planet.config, planet.grid.latitude(planet.grid.cellAt(x, z)))
                && MobSpawns.grazedGrasslandColumn(planet, x, z)
                && MobSpawns.thermal(planet, x, z) > MobSpawns.WARM_BAND;
    }

    static boolean owlPrairie(BurrowingOwl owl, ServerLevelAccessor world, ChunkAccess generated) {
        if (owl.level().dimension() != Level.OVERWORLD || WildCompanions.bonded(owl)) return false;
        var planet = MobSpawns.planet(world);
        if (planet == null) return false;
        var pos = owl.blockPosition();
        return owlPrairie(planet, pos, birthBiome(world, generated, pos));
    }

    // Approximate the High Arctic range of white-faced muskoxen. Latitude alone
    // would also include the ice cap, open sea and polar desert.
    static boolean highArctic(PlanetConfig config, double latitude) {
        return config.latitude() && Math.abs(latitude) >= 70.0 / 90.0
                && SeasonHemisphere.compassSide(config.topology(), latitude) == SeasonHemisphere.Side.NORTH;
    }

    static boolean northernTundra(PlanetModel planet, BlockPos pos) {
        if (planet == null) return false;
        int x = pos.getX(), z = pos.getZ();
        return highArctic(planet.config, planet.grid.latitude(planet.grid.cellAt(x, z)))
                && MobSpawns.tundraColumn(planet, x, z);
    }

    // The Tian Shan coat represents a regional population on wooded mountain
    // flanks. Only five base buckets can move, outside the reserved roll window.
    static boolean boarCandidate(UUID id) {
        return Integer.remainderUnsigned(id.hashCode(), 100) < 5 && ShinyCharm.standardFieldCandidate(id);
    }

    static boolean tianShan(WildBoar boar, ServerLevel level, ChunkAccess generated) {
        if (!boar.claimFreshCoat() || !boarCandidate(boar.getUUID()) || WildCompanions.bonded(boar)
                || boar.level().dimension() != Level.OVERWORLD) return false;
        var pos = boar.blockPosition();
        var chunk = local(level, generated, pos);
        return chunk != null && chunk.getPos().contains(pos) && chunk.getPersistedStatus().isOrAfter(ChunkStatus.BIOMES)
                && biome(chunk, pos).is(Biomes.WINDSWEPT_FOREST);
    }

    // Only the first four native UUID buckets can gain a rufous breast.
    static boolean barnCandidate(UUID id) {
        return Integer.remainderUnsigned(id.hashCode(), 100) < 4;
    }

    static boolean coolMeadow(ResourceKey<Biome> habitat) {
        return habitat == Biomes.MEADOW || HEATHER_MOOR.equals(habitat.identifier());
    }

    static boolean coolMeadow(org.realisticworldgen.planet.PlanetModel planet, int x, int z) {
        // meadowColumn already checks the owl's moisture, relief and temperature bounds.
        return MobSpawns.meadowColumn(planet, x, z) && MobSpawns.thermal(planet, x, z) < 0;
    }

    static boolean rufousBreast(HuntingOwl owl, ServerLevel level, ChunkAccess generated) {
        if (owl.snowy() || !owl.claimFreshCoat() || !barnCandidate(owl.getUUID())) return false;
        var pos = owl.blockPosition();
        var chunk = local(level, generated, pos);
        if (chunk == null) return false;
        var planet = MobSpawns.planet(owl.level());
        if (planet != null) return coolMeadow(planet, pos.getX(), pos.getZ());
        return biome(chunk, pos).unwrapKey().map(BirthHabitat::coolMeadow).orElse(false);
    }

    // Two dry highland habitats already support vicuñas. The wetter páramo
    // and ordinary mountain meadows keep the usual mix.
    static Bias vicuna(ResourceKey<Biome> habitat) {
        return habitat == FaunaBiomes.SALAR || RAINBOW_MOUNTAINS.equals(habitat.identifier())
                ? Bias.DRY_PUNA : Bias.NONE;
    }

    // Only the ends of the existing hedge range. The first (historically "warm")
    // drawing is White forefeet. The second is White cheeks with dark ears and toes.
    static Bias opossum(double thermal) {
        if (thermal >= MobSpawns.MEADOW_COLDEST && thermal < 0) return Bias.COOL_HEDGE;
        if (thermal >= .20 && thermal <= MobSpawns.HEDGE_WARMEST) return Bias.WARM_HEDGE;
        return Bias.NONE;
    }

    // Without a planet climate field, use the cooler and warmer habitats among
    // the species' woodland spawn biomes. A river can cross both climates.
    static Bias opossum(ResourceKey<Biome> habitat) {
        if (habitat == Biomes.BIRCH_FOREST || habitat == Biomes.OLD_GROWTH_BIRCH_FOREST) return Bias.COOL_HEDGE;
        return habitat == Biomes.SWAMP ? Bias.WARM_HEDGE : Bias.NONE;
    }

    static boolean canopy(ChunkAccess chunk, BlockPos pos) {
        return dogCover(pos, false, probe -> chunk.getBlockState(probe).is(BlockTags.LEAVES)) == Bias.WOODLAND;
    }

    // White coverage is intermediate in mixed grassland and trees. Use the
    // savanna canopy edge as a local proxy. Other biomes retain the two-column rule.
    static Bias dogCover(BlockPos pos, boolean savanna, Predicate<BlockPos> leaves) {
        var probe = new BlockPos.MutableBlockPos();
        int roof = 0;
        for (int dy = 2; dy <= 11; dy++) {
            if (leaves.test(probe.setWithOffset(pos, 0, dy, 0))) {
                roof = dy;
                break;
            }
        }
        int hits = roof == 0 ? 0 : 1;
        for (int dx = -4; dx <= 4; dx += 2) {
            int x = pos.getX() + dx;
            if ((x >> 4) != (pos.getX() >> 4)) continue;
            for (int dz = -4; dz <= 4; dz += 2) {
                if (dx == 0 && dz == 0) continue;
                int z = pos.getZ() + dz;
                if ((z >> 4) != (pos.getZ() >> 4)) continue;
                for (int y = pos.getY() + 2; y <= pos.getY() + 11; y++) {
                    if (!leaves.test(probe.set(x, y, z))) continue;
                    if (++hits == 2) return savanna && roof == 0 ? Bias.MIXED_SAVANNA : Bias.WOODLAND;
                    break;
                }
            }
        }
        // A compact crown directly overhead can fall between the two-block
        // samples. Confirm a second column at that height within this chunk.
        if (savanna && roof != 0) {
            for (var dir : Direction.Plane.HORIZONTAL) {
                probe.setWithOffset(pos, dir.getStepX(), roof, dir.getStepZ());
                if ((probe.getX() >> 4) == (pos.getX() >> 4) && (probe.getZ() >> 4) == (pos.getZ() >> 4)
                        && leaves.test(probe)) return Bias.WOODLAND;
            }
        }
        return savanna ? Bias.OPEN_SAVANNA : Bias.NONE;
    }

    // Craters of the Moon pikas tend to be darker on basalt flows. Ordinary
    // gray scree and other dark rocks are not evidence of a lava field.
    static Bias pika(BlockState rock) {
        return rock.is(Blocks.BASALT) || rock.is(Blocks.SMOOTH_BASALT)
                || PAHOEHOE.equals(BuiltInRegistries.BLOCK.getKey(rock.getBlock())) ? Bias.LAVA_FIELD : Bias.NONE;
    }

    // Slate is one of several desert bighorn coats. Favor the desert range
    // rather than every rocky peak or every block of gray stone.
    static Bias bighorn(ResourceKey<Biome> habitat) {
        return habitat == Biomes.BADLANDS || habitat == Biomes.ERODED_BADLANDS
                || habitat == Biomes.WOODED_BADLANDS || habitat == FaunaBiomes.SLOT_CANYON
                ? Bias.DESERT_RANGE : Bias.NONE;
    }

    static Bias soil(BlockState state) {
        if (state.is(Blocks.RED_SAND) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.TERRACOTTA)
                || state.is(Blocks.DYED_TERRACOTTA.pick(DyeColor.ORANGE)) || state.is(Blocks.DYED_TERRACOTTA.pick(DyeColor.RED))
                || state.is(Blocks.DYED_TERRACOTTA.pick(DyeColor.PINK))) return Bias.RED_SOIL;
        if (state.is(Blocks.GRAVEL) || state.is(Blocks.STONE) || state.is(Blocks.ANDESITE)
                || state.is(Blocks.DYED_TERRACOTTA.pick(DyeColor.LIGHT_GRAY)) || state.is(Blocks.DYED_TERRACOTTA.pick(DyeColor.GRAY)))
            return Bias.GRAY_SOIL;
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!id.getNamespace().equals("realistic_worldgen")) return Bias.NONE;
        return switch (id.getPath()) {
            case "pink_sand", "gilded_red_sand" -> Bias.RED_SOIL;
            case "desert_pavement", "shale_gravel", "slate_gravel", "andesite_gravel", "gneiss_gravel" -> Bias.GRAY_SOIL;
            default -> Bias.NONE;
        };
    }
}
