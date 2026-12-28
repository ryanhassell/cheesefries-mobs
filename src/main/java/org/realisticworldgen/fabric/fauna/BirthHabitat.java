package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.realisticworldgen.fabric.Squirrel;

/** A local bias at first insertion. A saved coat never depends on the animal's current position. */
final class BirthHabitat {
    private static final Identifier FYNBOS = Identifier.fromNamespaceAndPath("realistic_worldgen", "fynbos");
    private BirthHabitat() {}

    // Extra percentage points come only from the ordinary base slot. The rare draw ran first.
    // WARM and PALE are historical wire slots, not a rule about how a species is colored.
    enum Bias {
        NONE(0, 0), OPEN_SAVANNA(12, 2), WOODLAND(2, 13),
        SPRUCE(13, 0), RED_SOIL(14, 0), GRAY_SOIL(0, 14);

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
        var habitat = biome(chunk, pos);
        if (animal instanceof Squirrel) {
            return habitat.is(Biomes.TAIGA) || habitat.is(Biomes.OLD_GROWTH_SPRUCE_TAIGA)
                    || habitat.is(Biomes.SNOWY_TAIGA) || habitat.is(Biomes.GROVE) ? Bias.SPRUCE : Bias.NONE;
        }
        if (animal instanceof WildDog) {
            if (habitat.is(BiomeTags.IS_FOREST) || habitat.is(BiomeTags.IS_TAIGA)
                    || habitat.is(Biomes.WOODED_BADLANDS) || canopy(chunk, pos)) return Bias.WOODLAND;
            if (habitat.is(Biomes.SAVANNA) || habitat.is(Biomes.SAVANNA_PLATEAU)
                    || habitat.is(Biomes.WINDSWEPT_SAVANNA)) return Bias.OPEN_SAVANNA;
        }
        return Bias.NONE;
    }

    // No heightmap rebuild. At most 25 columns in the birth chunk get a bounded
    // leaf check, and we stop once we have two distinct canopy columns.
    static boolean canopy(ChunkAccess chunk, BlockPos pos) {
        var probe = new BlockPos.MutableBlockPos();
        int hits = 0;
        for (int dx = -4; dx <= 4; dx += 2) {
            int x = pos.getX() + dx;
            if ((x >> 4) != (pos.getX() >> 4)) continue;
            for (int dz = -4; dz <= 4; dz += 2) {
                int z = pos.getZ() + dz;
                if ((z >> 4) != (pos.getZ() >> 4)) continue;
                for (int y = pos.getY() + 2; y <= pos.getY() + 11; y++) {
                    if (!chunk.getBlockState(probe.set(x, y, z)).is(BlockTags.LEAVES)) continue;
                    if (++hits == 2) return true;
                    break;
                }
            }
        }
        return false;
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
