package org.realisticworldgen.fabric.fauna;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShinyCharmTests {
    @Test void fourOutcomesOfOneThousandWithNoBiasFromTheSexBit() {
        for (boolean legacy : new boolean[]{false, true}) {
            var parity = new HashSet<Integer>();
            for (int high = 0; high < 40; high++) {
                int baseline = 0, withCharm = 0;
                for (int i = 0; i < 1000; i++) {
                    // Enumerate a complete group in the low-word permutation.
                    long bits = (1000L * high + i) ^ (legacy ? 0 : high);
                    var id = new UUID(((long) high << 32) | 0x4123, Long.MIN_VALUE | bits);
                    var candidate = ShinyCharm.bonusCandidate(ShinyCharm.roll(id, legacy));
                    boolean shiny = ShinyCharm.natural(id, legacy) == ShinyCharm.SHINY;
                    if (legacy) assertEquals(RareCoat.present(id), shiny);
                    if (shiny) {
                        baseline++;
                        parity.add((int) (bits & 1));
                        assertFalse(candidate);
                    }
                    if (shiny || candidate) withCharm++;
                }
                assertEquals(1, baseline);
                assertEquals(4, withCharm);
            }
            if (!legacy) assertEquals(Set.of(0, 1), parity);
        }
    }

    private static UUID winner(UUID animal, List<UUID> players) {
        return players.stream().reduce((a,b) -> ShinyCharm.preferred(animal, a, b) ? a : b).orElseThrow();
    }

    @Test void oneUniformWinnerAmongPlayersEvenForConsecutiveCandidateIds() {
        var players = List.of(new UUID(1,2), new UUID(3,4), new UUID(5,6), new UUID(7,8));
        int[] selected = new int[4];
        for (int i = 0; i < 20000; i++) {
            var animal = new UUID(i, 1000L * i + 1 + i % 3);
            var first = winner(animal, players);
            assertEquals(first, winner(animal, players.reversed()));
            selected[players.indexOf(first)]++;
        }
        for (int count : selected) assertTrue(count > 4600 && count < 5400, "winner count " + count);
    }

    @Test void onlyExplicitLegacyEntriesCanLackANewRarePalette() {
        var enemies = Set.of("smoldered", "embered", "quicksilver_lurker");
        var old = Set.of("american_pika", "atlantic_puffin", "beaver", "black_bear", "brown_bear",
                "gemsbok", "jaguar", "maned_wolf", "opossum", "plains_zebra", "springbok", "tapir",
                "wolverine", "stoat", "frostling", "cave_cricket", "yak", "squirrel", "capybara", "sea_otter",
                "pyre_wisp", "furnace_maw", "geode_mimic", "soul_lantern", "basalt_sentinel",
                "veilwing", "astral_bell", "chorus_oracle", "rift_bound", "star_weaver");
        int vanilla = 0;
        for (var row : WildlifeMorphs.forms().entrySet()) {
            var species = row.getKey();
            if (enemies.contains(species)) {
                assertEquals(List.of("base"), row.getValue());
                continue;
            }
            if (species.startsWith("minecraft_")) vanilla++;
            assertTrue(row.getValue().size() >= 3, species);
            var names = new HashSet<String>();
            for (String form : row.getValue()) {
                String name = WildlifeChecklist.label(species + "." + form);
                assertTrue(names.add(name), "duplicate visible form name " + species + " " + name);
            }
            assertEquals("shiny", row.getValue().getLast(), species);
            assertEquals(old.contains(species), WildlifeMorphs.palette(species, "shiny") == null, species);
            if (row.getValue().equals(List.of("base", "warm", "pale", "shiny"))
                    && !ExtraCoats.catalog().containsKey(species)) {
                var warm = WildlifeMorphs.palette(species, "warm");
                var pale = WildlifeMorphs.palette(species, "pale");
                assertNotNull(warm, species);
                assertNotNull(pale, species);
                assertNotEquals(warm, pale);
                assertNull(WildlifeMorphs.palette(species, "base"));
            }
        }
        assertEquals(44, vanilla);
    }

    @Test void iconIsLinkedAndRecipeUnlocksOnTheStar() throws IOException {
        var assets = "/assets/realistic_worldgen/";
        try (var in = getClass().getResourceAsStream(assets + "textures/item/shiny_charm.png")) {
            var icon = ImageIO.read(in);
            assertEquals(16, icon.getWidth());
            assertEquals(16, icon.getHeight());
            assertEquals(0, icon.getRGB(0, 0));
        }
        for (var file : List.of("items/shiny_charm.json", "models/item/shiny_charm.json")) {
            assertTrue(json(assets + file).contains("realistic_worldgen:item/shiny_charm"));
        }
        String unlock = json("/data/realistic_worldgen/advancement/recipes/tools/shiny_charm.json");
        assertTrue(unlock.contains("minecraft:nether_star"));
        assertTrue(unlock.contains("realistic_worldgen:shiny_charm"));
        assertTrue(json(assets + "lang/en_us.json").contains("item.realistic_worldgen.shiny_charm"));
    }

    private String json(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).toString();
        }
    }
}
