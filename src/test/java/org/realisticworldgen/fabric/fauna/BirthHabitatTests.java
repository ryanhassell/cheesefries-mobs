package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.PlanetModel;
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
        ratios(BirthHabitat.Bias.MIXED_SAVANNA, 55, 22, 23);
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

    @Test void highArcticMeansTheFarNorthOnlyWhenLatitudeIsEnabled() {
        double edge = 70.0 / 90.0;
        for (var topology : PlanetConfig.Topology.values()) {
            double north = topology == PlanetConfig.Topology.CUBE ? 1 : -1;
            var enabled = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, true);
            var disabled = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, false);
            assertTrue(BirthHabitat.highArctic(enabled, north * edge));
            assertFalse(BirthHabitat.highArctic(enabled, north * Math.nextDown(edge)));
            assertFalse(BirthHabitat.highArctic(enabled, -north * .9));
            assertFalse(BirthHabitat.highArctic(enabled, 0));
            assertFalse(BirthHabitat.highArctic(disabled, north * .9));
        }
        assertFalse(BirthHabitat.northernTundra(null, BlockPos.ZERO));
    }

    @Test void tianShanBoarsOnlyUseFiveNativeBucketsInAnExistingHabitat() {
        assertEquals(java.util.List.of("base", "warm", "pale"), WildlifeMorphs.forms().get("wild_boar"));
        assertTrue(VanillaHabitats.accepts("wild_boar", "windswept_forest"));
        assertTrue(BiomeResidents.includes("windswept_forest", "wild_boar"));
        int changed = 0;
        for (int draw = 0; draw < 1000; draw++) for (int slot = 0; slot < 100; slot++) {
            var id = new UUID(draw ^ slot, draw);
            boolean allowed = BirthHabitat.boarCandidate(id);
            assertEquals(slot < 5 && draw >= 4, allowed);
            if (allowed) {
                assertEquals(0, ShinyCharm.natural(id, false));
                changed++;
            }
        }
        assertEquals(4980, changed);
        assertFalse(BirthHabitat.boarCandidate(new UUID(5L << 32, 5))); // mixed roll zero
    }

    @Test void whiteFacesUseFiveNativeBucketsOutsideAllReservedDraws() {
        assertEquals(java.util.List.of("base", "warm"), WildlifeMorphs.forms().get("musk_ox"));
        int changed = 0;
        for (int draw = 0; draw < 1000; draw++) for (int slot = 0; slot < 100; slot++) {
            var id = new UUID(draw ^ slot, draw);
            assertEquals(draw, ShinyCharm.roll(id, false));
            boolean candidate = ShinyCharm.muskOxCandidate(id);
            assertEquals(slot < 5 && draw >= 4, candidate);
            if (candidate) {
                assertEquals(0, ShinyCharm.natural(id, false));
                changed++;
            }
        }
        assertEquals(5 * 996, changed);
        // Zero on the mixed roll even though the low word alone would allow this UUID.
        assertFalse(ShinyCharm.muskOxCandidate(new UUID(5L << 32, 5)));
        assertTrue(BiomeResidents.includes("patterned_ground", "musk_ox"));
    }

    @Test void blackBeardsUseOnlyFourNativeBucketsAndLeaveAllReservedDrawsAlone() {
        assertEquals(java.util.List.of("base", "warm"), WildlifeMorphs.forms().get("wildebeest"));
        assertTrue(BiomeResidents.includes("savanna", "wildebeest"));
        int changed = 0;
        for (int draw = 0; draw < 1000; draw++) for (int slot = 0; slot < 100; slot++) {
            var id = new UUID(draw ^ slot, draw);
            boolean candidate = BirthHabitat.wildebeestCandidate(id);
            assertEquals(slot < 4 && draw >= 4, candidate);
            if (candidate) {
                assertEquals(0, ShinyCharm.natural(id, false));
                changed++;
            }
        }
        assertEquals(3984, changed);
        assertFalse(BirthHabitat.wildebeestCandidate(new UUID(5L << 32, 5))); // zero on the mixed roll
    }

    @Test void southernOstrichesKeepEveryExistingCoatAndReservedDraw() {
        assertEquals(java.util.List.of("base", "warm"), WildlifeMorphs.forms().get("ostrich"));
        assertEquals("v2:ostrich.warm", WildlifeMigration.locationKey("ostrich.warm"));
        int changes = 0;
        for (int draw = 0; draw < 1000; draw++) for (int slot = 0; slot < 100; slot++) {
            var id = new UUID(draw ^ slot, draw);
            boolean extra = BirthHabitat.ostrichCandidate(id);
            assertEquals(slot < 3 && draw >= 4, extra);
            if (extra) {
                assertEquals(0, ShinyCharm.natural(id, false));
                changes++;
            }
        }
        assertEquals(2988, changes);
        assertFalse(BirthHabitat.ostrichCandidate(new UUID(5L << 32, 5)));
    }

    @Test void southernOstrichesNeedDryGrazingLandInTheSouthernBand() {
        for (var topology : PlanetConfig.Topology.values()) {
            double south = topology == PlanetConfig.Topology.CUBE ? -1 : 1;
            var on = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, true);
            var off = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, false);
            for (double edge : new double[]{18.0 / 90, 35.0 / 90}) {
                assertTrue(BirthHabitat.ostrichRange(on, south * edge));
                assertFalse(BirthHabitat.ostrichRange(on, -south * edge));
                assertFalse(BirthHabitat.ostrichRange(off, south * edge));
            }
            assertFalse(BirthHabitat.ostrichRange(on, south * Math.nextDown(18.0 / 90)));
            assertFalse(BirthHabitat.ostrichRange(on, south * Math.nextUp(35.0 / 90)));
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var config = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, PlanetConfig.Topology.BOUNDED, true, .4, .5);
        var planet = new PlanetModel(847, config);
        assertTrue(BiomeResidents.includes("savanna", "ostrich"));
        assertFalse(BirthHabitat.southernThorn(null, BlockPos.ZERO));
        assertTrue(BirthHabitat.southernThorn(planet, new BlockPos(-4448, 67, 1248)));
        // Wetter savanna at the same latitude, unsuitable thorn ground, equatorial and northern thorn.
        for (var pos : java.util.List.of(new BlockPos(-4384, 81, 1184), new BlockPos(-4576, 65, 1376),
                new BlockPos(-4448, 103, 224), new BlockPos(-4384, 98, -352)))
            assertFalse(BirthHabitat.southernThorn(planet, pos), pos::toString);
    }

    @Test void plateauWrensTakeOnlyThreeBaseBucketsAndKeepTheExistingKeys() {
        assertEquals(java.util.List.of("base", "warm"), WildlifeMorphs.forms().get("canyon_wren"));
        assertEquals("v2:canyon_wren.warm", WildlifeMigration.locationKey("canyon_wren.warm"));
        assertEquals("canyon_wren.base", WildlifeMigration.locationKey("canyon_wren.base"));
        assertEquals("warm", WildlifeMorphs.rolledForm("canyon_wren", (byte) 1));
        int moved = 0;
        for (int draw = 0; draw < 1000; draw++) for (int slot = 0; slot < 100; slot++) {
            var id = new UUID(draw ^ slot, draw);
            boolean extra = BirthHabitat.wrenCandidate(id);
            assertEquals(slot < 3 && draw >= 4, extra);
            if (extra) {
                assertEquals(0, ShinyCharm.natural(id, false));
                moved++;
            }
        }
        assertEquals(2988, moved);
        assertFalse(BirthHabitat.wrenCandidate(new UUID(5L << 32, 5)));
    }

    @Test void plateauWrensNeedNorthernLatitudeAndHighNaturalGround() {
        for (var topology : PlanetConfig.Topology.values()) {
            double north = topology == PlanetConfig.Topology.CUBE ? 1 : -1;
            var on = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, true);
            var off = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, false);
            for (double edge : new double[]{18.0 / 90, 23.0 / 90}) {
                assertTrue(BirthHabitat.wrenRange(on, north * edge));
                assertFalse(BirthHabitat.wrenRange(on, -north * edge));
                assertFalse(BirthHabitat.wrenRange(off, north * edge));
            }
            assertFalse(BirthHabitat.wrenRange(on, north * Math.nextDown(18.0 / 90)));
            assertFalse(BirthHabitat.wrenRange(on, north * Math.nextUp(23.0 / 90)));
        }
        assertTrue(BiomeResidents.includes("stone_forest", "canyon_wren"));
        assertFalse(BirthHabitat.wrenUpland(null, BlockPos.ZERO));
        var config = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, PlanetConfig.Topology.BOUNDED, true, .4, .5);
        var planet = new PlanetModel(847, config);
        // At 19.69° N check the height boundary, a low ledge and a tower over low natural ground.
        assertTrue(BirthHabitat.wrenUpland(planet, new BlockPos(-3776, 115, -1344)));
        assertTrue(BirthHabitat.wrenUpland(planet, new BlockPos(-3776, 111, -1344)));
        assertFalse(BirthHabitat.wrenUpland(planet, new BlockPos(-3776, 110, -1344)));
        assertFalse(BirthHabitat.wrenUpland(planet, new BlockPos(3776, 150, -1344)));
        assertFalse(BirthHabitat.wrenUpland(planet, new BlockPos(-4400, 113, -576)));
    }

    @Test void yucatanIsNorthernAndPreservesBothExistingRegionalDraws() {
        assertEquals(java.util.List.of("base", "warm", "pale"), WildlifeMorphs.forms().get("spider_monkey"));
        for (var topology : PlanetConfig.Topology.values()) {
            double north = topology == PlanetConfig.Topology.CUBE ? 1 : -1;
            var on = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, true);
            var off = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, false);
            for (double edge : new double[]{16.0 / 90, 22.0 / 90}) {
                assertTrue(BirthHabitat.yucatanRange(on, north * edge));
                assertFalse(BirthHabitat.yucatanRange(on, -north * edge));
                assertFalse(BirthHabitat.yucatanRange(off, north * edge));
            }
            assertFalse(BirthHabitat.yucatanRange(on, north * Math.nextDown(16.0 / 90)));
            assertFalse(BirthHabitat.yucatanRange(on, north * Math.nextUp(22.0 / 90)));
        }
        for (int draw = 0; draw < 1000; draw++) for (int slot = 0; slot < 100; slot++) {
            var id = new UUID(draw ^ slot, draw);
            assertEquals(slot < 3 && draw >= 4, BirthHabitat.yucatanCandidate(id));
            if (BirthHabitat.yucatanCandidate(id)) assertEquals(0, ShinyCharm.natural(id, false));
        }
    }

    @Test void floridaMarkingsFollowTheNorthernBandOnlyWithLatitude() {
        for (var topology : PlanetConfig.Topology.values()) {
            double north = topology == PlanetConfig.Topology.CUBE ? 1 : -1;
            var on = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, true);
            var off = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, false);
            for (double edge : new double[]{25.0 / 90, 30.0 / 90}) {
                assertTrue(BirthHabitat.floridaRange(on, north * edge));
                assertFalse(BirthHabitat.floridaRange(on, -north * edge));
                assertFalse(BirthHabitat.floridaRange(off, north * edge));
            }
            assertFalse(BirthHabitat.floridaRange(on, north * Math.nextDown(25.0 / 90)));
            assertFalse(BirthHabitat.floridaRange(on, north * Math.nextUp(30.0 / 90)));
        }
    }

    @Test void burrowingOwlSpotsNeedWarmOpenPlainsInRange() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var config = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, PlanetConfig.Topology.BOUNDED, true, .4, .5);
        var planet = new PlanetModel(1701, config);
        var grass = new BlockPos(-4832, 82, -1888);
        assertTrue(BiomeResidents.includes("plains", "burrowing_owl"));
        assertTrue(BirthHabitat.owlPrairie(planet, grass, Biomes.PLAINS));
        assertFalse(BirthHabitat.owlPrairie(null, grass, Biomes.PLAINS));
        assertFalse(BirthHabitat.owlPrairie(planet, grass, null));
        assertFalse(BirthHabitat.owlPrairie(planet, grass, Biomes.SAVANNA));
        assertFalse(BirthHabitat.owlPrairie(planet, grass, Biomes.SUNFLOWER_PLAINS));
        // Same biome key, but outside the band, too cool, or unsuitable ground.
        assertFalse(BirthHabitat.owlPrairie(planet, new BlockPos(1504, 164, -2272), Biomes.PLAINS));
        assertFalse(BirthHabitat.owlPrairie(planet, new BlockPos(736, 154, -1824), Biomes.PLAINS));
        assertFalse(BirthHabitat.owlPrairie(planet, new BlockPos(-5184, 89, -1888), Biomes.PLAINS));
    }

    @Test void finRimsFavorOnlyWarmBluegillPondsInTheNorthernBand() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var config = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, PlanetConfig.Topology.BOUNDED, true, .4, 2);
        var planet = new PlanetModel(1701, config);
        var swamp = new BlockPos(-3824, 70, -1616);
        var river = new BlockPos(-3952, 69, -1680);
        assertFalse(BirthHabitat.warmBluegillWater(.13));
        assertTrue(BirthHabitat.warmBluegillWater(Math.nextUp(.13)));
        assertTrue(BirthHabitat.warmBluegillWater(.40));
        assertFalse(BirthHabitat.warmBluegillWater(Math.nextUp(.40)));
        assertTrue(VanillaHabitats.accepts("bluegill", "river"));
        assertTrue(VanillaHabitats.accepts("bluegill", "swamp"));
        assertTrue(BirthHabitat.coppernosePond(planet, swamp, Biomes.SWAMP));
        assertTrue(BirthHabitat.coppernosePond(planet, river, Biomes.RIVER));
        assertFalse(BirthHabitat.coppernosePond(null, river, Biomes.RIVER));
        assertFalse(BirthHabitat.coppernosePond(planet, river, null));
        assertFalse(BirthHabitat.coppernosePond(planet, river, Biomes.PLAINS));
        // Warm ponds too far north and in the southern hemisphere, then dry ground within the band.
        assertFalse(BirthHabitat.coppernosePond(planet, new BlockPos(-3376, 68, -1936), Biomes.RIVER));
        assertFalse(BirthHabitat.coppernosePond(planet, new BlockPos(2512, 63, 1808), Biomes.RIVER));
        assertFalse(BirthHabitat.coppernosePond(planet, new BlockPos(-5104, 99, -1552), Biomes.RIVER));
    }

    @Test void onlyNewWildBluegillUseThePond() {
        assertEquals(java.util.List.of("base", "field_a"), WildlifeMorphs.forms().get("bluegill"));
        for (String key : java.util.List.of("bluegill.base", "bluegill.field_a"))
            assertEquals(key, WildlifeMigration.locationKey(key));
        for (String retired : java.util.List.of("bluegill.warm", "bluegill.pale"))
            assertEquals("v2:" + retired, WildlifeMigration.locationKey(retired));
        var id = new UUID(138L ^ Long.rotateLeft(8, 23), 8);
        assertEquals(ShinyCharm.FRESH_BASE, ShinyCharm.freshFieldChoice(id));
        for (var reason : EntitySpawnReason.values()) {
            boolean wild = reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION;
            assertEquals(ShinyCharm.FRESH_BASE, ShinyCharm.bluegillChoice(id, reason, () -> false));
            assertEquals(wild ? ShinyCharm.FRESH_FIELD_A : ShinyCharm.FRESH_BASE,
                    ShinyCharm.bluegillChoice(id, reason, () -> {
                        assertTrue(wild, reason::name);
                        return true;
                    }));
        }
        assertEquals(ShinyCharm.FRESH_BASE, ShinyCharm.bluegillChoice(id, null, () -> fail("unknown origin")));
    }

    @Test void regionalMarkingsKeepEveryOriginalHitAndSkipTheReservedWindow() {
        assertEquals(java.util.List.of("base", "field_a"), WildlifeMorphs.forms().get("burrowing_owl"));
        // Cancel the low word's rotation to hold the five field bits at 0, 16, 1 and 17.
        for (int word : new int[]{0, 3, 138, 13}) for (long draw = 0; draw < 1000; draw++) {
            long low = draw ^ (draw >>> 9);
            var id = new UUID(word ^ Long.rotateLeft(low, 23), low);
            assertEquals(draw, ShinyCharm.roll(id, false));
            byte old = word == 0 || word == 3 ? ShinyCharm.FRESH_FIELD_A : ShinyCharm.FRESH_BASE;
            assertEquals(old, ShinyCharm.freshFieldChoice(id));
            assertEquals(old, ShinyCharm.regionalFieldChoice(id, () -> false));
            boolean extra = word == 138 && draw >= 4;
            byte local = ShinyCharm.regionalFieldChoice(id, () -> {
                assertTrue(extra, "only the extra ordinary slot needs the birth column");
                return true;
            });
            assertEquals(extra ? ShinyCharm.FRESH_FIELD_A : old, local);
            assertEquals(local, ShinyCharm.bluegillChoice(id, EntitySpawnReason.NATURAL, () -> true));
            assertEquals(old, ShinyCharm.bluegillChoice(id, EntitySpawnReason.SPAWN_ITEM_USE, () -> true));
        }
    }

    @Test void zebraLatitudeFollowsTheCompassAcrossAllLayouts() {
        double edge = 15.0 / 90.0;
        for (var topology : PlanetConfig.Topology.values()) {
            double south = topology == PlanetConfig.Topology.CUBE ? -1 : 1;
            var enabled = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, true);
            var disabled = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, topology, false);
            assertTrue(BirthHabitat.southernZebraRange(enabled, south * edge));
            assertFalse(BirthHabitat.southernZebraRange(enabled, south * Math.nextDown(edge)));
            assertFalse(BirthHabitat.southernZebraRange(enabled, -south * edge));
            assertFalse(BirthHabitat.southernZebraRange(enabled, 0));
            assertFalse(BirthHabitat.southernZebraRange(disabled, south * .5));
        }
        assertFalse(BirthHabitat.southernSavanna(null, BlockPos.ZERO));
    }

    @Test void zebraPreferenceNeedsTheActualHotSavannaColumn() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var config = new PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63, PlanetConfig.Topology.BOUNDED, true, .4, .5);
        var planet = new PlanetModel(847, config);
        var id = new UUID(0x714752, 5);
        assertTrue(ShinyCharm.zebraFieldCandidate(id));
        // Southern hot thorn, then northern and equatorial savanna, hot desert, warm scrub and cool steppe.
        var south = new BlockPos(-4496, 64, 1328);
        assertEquals(1, ShinyCharm.zebraChoice(id, () -> BirthHabitat.southernSavanna(planet, south)));
        for (var pos : java.util.List.of(new BlockPos(-5136, 64, -208), new BlockPos(-5136, 64, 48),
                new BlockPos(304, 64, 1200), new BlockPos(-5008, 64, 1840), new BlockPos(-5008, 64, 2096))) {
            assertEquals(8, ShinyCharm.zebraChoice(id, () -> BirthHabitat.southernSavanna(planet, pos)), pos::toString);
        }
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

    @Test void wildDogsDistinguishOpenGrassTreeEdgesAndShade() {
        var pos = new BlockPos(8, 80, 8);
        var leaves = new java.util.HashSet<BlockPos>();
        var overhead = pos.above(5);
        var before = BirthHabitat.Bias.OPEN_SAVANNA;
        assertEquals(before, BirthHabitat.dogCover(pos, true, leaves::contains));
        leaves.add(overhead.east(2));
        leaves.add(overhead.east(2).above());
        assertEquals(before, BirthHabitat.dogCover(pos, true, leaves::contains), "one column");
        leaves.add(overhead.east(4));
        assertEquals(BirthHabitat.Bias.MIXED_SAVANNA, BirthHabitat.dogCover(pos, true, leaves::contains));
        assertEquals(BirthHabitat.Bias.WOODLAND, BirthHabitat.dogCover(pos, false, leaves::contains));
        leaves.add(overhead);
        assertEquals(BirthHabitat.Bias.WOODLAND, BirthHabitat.dogCover(pos, true, leaves::contains));
        leaves.clear();
        leaves.add(overhead);
        assertEquals(before, BirthHabitat.dogCover(pos, true, leaves::contains), "single leaf");
        leaves.add(overhead.north());
        assertEquals(BirthHabitat.Bias.WOODLAND, BirthHabitat.dogCover(pos, true, leaves::contains), "compact crown");
        assertEquals(BirthHabitat.Bias.NONE, BirthHabitat.dogCover(pos, false, leaves::contains));
    }

    @Test void wildDogCanopyChecksStayWithinTheBirthChunk() {
        for (int x : new int[]{-17, -16, -1, 0, 8, 15}) {
            var pos = new BlockPos(x, 80, x);
            int[] reads = {0};
            assertEquals(BirthHabitat.Bias.OPEN_SAVANNA, BirthHabitat.dogCover(pos, true, probe -> {
                assertEquals(x >> 4, probe.getX() >> 4);
                assertEquals(x >> 4, probe.getZ() >> 4);
                assertTrue(probe.getY() >= 82 && probe.getY() <= 91);
                reads[0]++;
                return probe.equals(pos.above(11));
            }));
            assertTrue(reads[0] <= 254);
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
