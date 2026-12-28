package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BirthHabitatTests {
    @Test void eachPreferenceTakesOnlyOrdinaryBaseSlots() {
        // Xor the same word into the low and high bits. Exercise every bucket exactly once.
        for (int i = 0; i < 100; i++) {
            var id = new UUID(0x53, 0x53 ^ i);
            byte ordinary = ExtraCoats.ordinary(id);
            assertEquals(i, Integer.remainderUnsigned(id.hashCode(), 100));
            assertEquals(ordinary, BirthHabitat.Bias.NONE.ordinary(id));
            for (var bias : BirthHabitat.Bias.values()) {
                var local = bias.ordinary(id);
                assertTrue(local >= 0 && local <= 2);
                if (ordinary != 0) assertEquals(ordinary, local);
            }
        }
        ratios(BirthHabitat.Bias.NONE, 70, 15, 15);
        ratios(BirthHabitat.Bias.WOODLAND, 55, 17, 28);
        ratios(BirthHabitat.Bias.OPEN_SAVANNA, 56, 27, 17);
        ratios(BirthHabitat.Bias.SPRUCE, 57, 28, 15);
        ratios(BirthHabitat.Bias.RED_SOIL, 56, 29, 15);
        ratios(BirthHabitat.Bias.GRAY_SOIL, 56, 15, 29);
        ratios(BirthHabitat.Bias.LAVA_FIELD, 58, 27, 15);
        ratios(BirthHabitat.Bias.DESERT_RANGE, 62, 23, 15);
    }

    @Test void lavaFieldPikasFavorBasaltRatherThanEveryDarkOrRockySurface() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (var rock : java.util.List.of(Blocks.BASALT, Blocks.SMOOTH_BASALT))
            assertEquals(BirthHabitat.Bias.LAVA_FIELD, BirthHabitat.pika(rock.defaultBlockState()));
        for (var rock : java.util.List.of(Blocks.STONE, Blocks.GRAVEL, Blocks.BLACKSTONE,
                Blocks.DEEPSLATE, Blocks.POLISHED_BASALT, Blocks.OBSIDIAN, Blocks.LAVA, Blocks.AIR))
            assertEquals(BirthHabitat.Bias.NONE, BirthHabitat.pika(rock.defaultBlockState()));
    }

    @Test void desertBighornsFavorBadlandsAndSlotCanyonsOnly() {
        for (var key : java.util.List.of(Biomes.BADLANDS, Biomes.ERODED_BADLANDS,
                Biomes.WOODED_BADLANDS, FaunaBiomes.SLOT_CANYON))
            assertEquals(BirthHabitat.Bias.DESERT_RANGE, BirthHabitat.bighorn(key));
        for (var key : java.util.List.of(Biomes.STONY_PEAKS, Biomes.WINDSWEPT_GRAVELLY_HILLS,
                Biomes.WINDSWEPT_HILLS, Biomes.SAVANNA, Biomes.PLAINS))
            assertEquals(BirthHabitat.Bias.NONE, BirthHabitat.bighorn(key));
    }

    @Test void bothLocalLooksUseOnlyTheExistingFirstOrdinaryDrawing() {
        for (String species : java.util.List.of("american_pika", "bighorn_sheep")) {
            assertEquals(java.util.List.of("base", "warm"), WildlifeMorphs.forms().get(species));
            assertEquals(species + ".warm", WildlifeMorphs.skinPalette(species, "warm").design());
            assertEquals("base", WildlifeMorphs.rolledForm(species, ShinyCharm.SHINY));
            var bias = species.equals("american_pika") ? BirthHabitat.Bias.LAVA_FIELD : BirthHabitat.Bias.DESERT_RANGE;
            int marked = 0;
            for (int i = 0; i < 100; i++) {
                var id = new UUID(0x53, 0x53 ^ i);
                if (WildlifeMorphs.rolledForm(species, bias.ordinary(id)).equals("warm")) marked++;
            }
            assertEquals(species.equals("american_pika") ? 27 : 23, marked);
        }
    }

    @Test void habitatReadsOnlyCoverBucketsThatCanChange() {
        for (int sign : new int[]{0, Integer.MIN_VALUE}) {
            for (int i = 0; i < 100; i++) {
                UUID id = new UUID(0, sign | i);
                byte original = ExtraCoats.ordinary(id);
                boolean changes = false;
                for (var bias : BirthHabitat.Bias.values()) {
                    if (bias.ordinary(id) != original) changes = true;
                }
                assertEquals(changes, ShinyCharm.needsHabitat(id), id.toString());
            }
        }
    }

    private static void ratios(BirthHabitat.Bias habitat, int base, int first, int second) {
        int[] counts = new int[3];
        for (int i = 0; i < 100; i++) counts[habitat.ordinary(new UUID(0, i))]++;
        assertArrayEquals(new int[] {base, first, second}, counts, habitat.name());
    }

    @Test void fynbosAddsOneOrdinarySlotAndPreservesEveryOtherChameleonDraw() {
        int open = 0, local = 0;
        for (int i = 0; i < 65536; i++) {
            UUID id = new UUID(0x51A5D00DL, i);
            var other = ShinyCharm.dwarfChoice(id, false);
            var fynbos = ShinyCharm.dwarfChoice(id, true);
            assertEquals(ShinyCharm.freshFieldChoice(id), other);
            assertTrue(fynbos == ShinyCharm.FRESH_BASE || fynbos == ShinyCharm.FRESH_FIELD_A);
            if (other == ShinyCharm.FRESH_FIELD_A) {
                open++;
                assertEquals(other, fynbos);
            }
            if (fynbos == ShinyCharm.FRESH_FIELD_A) local++;
        }
        assertEquals(4096, open, 260);
        assertEquals(8192, local, 390);
    }
}
