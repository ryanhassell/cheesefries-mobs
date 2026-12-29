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
        ratios(BirthHabitat.Bias.COOL_HEDGE, 62, 23, 15);
        ratios(BirthHabitat.Bias.WARM_HEDGE, 62, 15, 23);
        ratios(BirthHabitat.Bias.DRY_PUNA, 64, 21, 15);
        ratios(BirthHabitat.Bias.LAVA_FIELD, 58, 27, 15);
        ratios(BirthHabitat.Bias.DESERT_RANGE, 62, 23, 15);
    }

    @Test void opossumsUseTheEdgesOfTheHedgeClimateAndBothExistingDrawings() {
        assertEquals(BirthHabitat.Bias.COOL_HEDGE, BirthHabitat.opossum(-.13));
        assertEquals(BirthHabitat.Bias.COOL_HEDGE, BirthHabitat.opossum(-.001));
        assertEquals(BirthHabitat.Bias.WARM_HEDGE, BirthHabitat.opossum(.20));
        assertEquals(BirthHabitat.Bias.WARM_HEDGE, BirthHabitat.opossum(.30));
        for (double thermal : new double[]{-.131, 0, .199, .301, Double.NaN})
            assertEquals(BirthHabitat.Bias.NONE, BirthHabitat.opossum(thermal));
        assertEquals(BirthHabitat.Bias.COOL_HEDGE, BirthHabitat.opossum(Biomes.OLD_GROWTH_BIRCH_FOREST));
        assertEquals(BirthHabitat.Bias.NONE, BirthHabitat.opossum(Biomes.RIVER));
        assertEquals(BirthHabitat.Bias.NONE, BirthHabitat.opossum(Biomes.DESERT));
        assertEquals(java.util.List.of("base", "warm", "pale", "shiny"), WildlifeMorphs.forms().get("opossum"));
        assertTrue(WildlifeMorphs.legacyRoll("opossum"));
        for (String slot : java.util.List.of("warm", "pale"))
            assertEquals("opossum." + slot, WildlifeMorphs.skinPalette("opossum", slot).design());
    }

    @Test void barnOwlsGainRufousBreastsOnlyFromFourNativeBuckets() {
        assertEquals(java.util.List.of("base", "warm", "pale"), WildlifeMorphs.forms().get("barn_owl"));
        int[] counts = new int[3];
        for (int i = 0; i < 100; i++) {
            var id = new UUID(77 ^ i, 77);
            int slot = ExtraCoats.ordinary(id);
            assertEquals(i < 4, BirthHabitat.barnCandidate(id));
            if (BirthHabitat.barnCandidate(id)) assertEquals(0, slot);
            counts[BirthHabitat.barnCandidate(id) ? 1 : slot]++;
        }
        assertArrayEquals(new int[]{66, 19, 15}, counts);
        assertTrue(BiomeResidents.includes("meadow", "barn_owl"));
        assertTrue(BiomeResidents.includes("heather_moor", "barn_owl"));
        assertTrue(BirthHabitat.coolMeadow(Biomes.MEADOW));
        for (var key : java.util.List.of(Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.SNOWY_PLAINS))
            assertFalse(BirthHabitat.coolMeadow(key));
        for (String namespace : java.util.List.of("realistic_worldgen", "other")) {
            for (String path : java.util.List.of("heather_moor", "gale_steppe", "prairie_potholes", "limnic_gas")) {
                var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                        net.minecraft.resources.Identifier.fromNamespaceAndPath(namespace, path));
                assertEquals(namespace.equals("realistic_worldgen") && path.equals("heather_moor"),
                        BirthHabitat.coolMeadow(key));
            }
        }
    }

    @Test void southernVicunasGainOnlySixNativeOutcomesInTwoDryHighlands() {
        for (String path : java.util.List.of("salar", "rainbow_mountains", "paramo")) {
            assertTrue(BiomeResidents.includes(path, "vicuna"));
            for (String namespace : java.util.List.of("realistic_worldgen", "other")) {
                var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                        net.minecraft.resources.Identifier.fromNamespaceAndPath(namespace, path));
                var expected = namespace.equals("realistic_worldgen") && !path.equals("paramo")
                        ? BirthHabitat.Bias.DRY_PUNA : BirthHabitat.Bias.NONE;
                assertEquals(expected, BirthHabitat.vicuna(key));
            }
        }
        for (var key : java.util.List.of(Biomes.DESERT, Biomes.BADLANDS, Biomes.MEADOW, Biomes.SNOWY_SLOPES))
            assertEquals(BirthHabitat.Bias.NONE, BirthHabitat.vicuna(key));
        assertEquals(java.util.List.of("base", "warm"), WildlifeMorphs.forms().get("vicuna"));
        for (int i = 0; i < 100; i++) {
            var id = new UUID(1000 ^ i, 1000);
            String usual = WildlifeMorphs.rolledForm("vicuna", ExtraCoats.ordinary(id));
            String local = WildlifeMorphs.rolledForm("vicuna", BirthHabitat.Bias.DRY_PUNA.ordinary(id));
            assertEquals(i < 6 ? "warm" : usual, local);
        }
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

    @Test void mottlingUsesOnlyTheRockyMembersOfTheShoreSpawnPalette() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (var rock : java.util.List.of(Blocks.STONE, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.BASALT, Blocks.CALCITE))
            assertTrue(BirthHabitat.shoreRock(rock.defaultBlockState()));
        for (var other : java.util.List.of(Blocks.MUD, Blocks.CLAY, Blocks.MUDDY_MANGROVE_ROOTS, Blocks.SAND,
                Blocks.RED_SAND, Blocks.GRAVEL, Blocks.AIR, Blocks.BLACKSTONE, Blocks.WATER))
            assertFalse(BirthHabitat.shoreRock(other.defaultBlockState()));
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
