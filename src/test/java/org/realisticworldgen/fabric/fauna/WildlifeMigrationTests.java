package org.realisticworldgen.fabric.fauna;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WildlifeSightings.Locations;
import org.realisticworldgen.fabric.fauna.WildlifeSightings.Place;

import static org.junit.jupiter.api.Assertions.*;

class WildlifeMigrationTests {
    private static final Place HOME = new Place(Identifier.parse("minecraft:overworld"), 3, -80);
    private static final Place FAR = new Place(Identifier.parse("minecraft:the_nether"), -5, 33);
    private static final String FIRST = "2024-04-01 15:01:09 +0000", LATER = "2024-04-09 09:30:00 +0000";

    private static JsonObject file(String id) throws IOException {
        String resource = "/data/realistic_worldgen/advancement/wildlife/"+id+".json";
        try (var in = WildlifeMigrationTests.class.getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static AdvancementProgress loaded(String archive, String... pairs) throws IOException {
        var criteria = new JsonObject();
        for (int i=0; i<pairs.length; i+=2) criteria.addProperty(pairs[i], pairs[i+1]);
        var json = new JsonObject();
        json.add("criteria", criteria);
        json.addProperty("done", false);
        var earned = AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        earned.update(AdvancementRequirements.allOf(file(archive).getAsJsonObject("criteria").keySet()));
        return earned;
    }

    @Test void oldAdvancementIdsRetainExactlyThePublishedR121Criteria() throws Exception {
        for (var row : Map.of(
                "field_guide", "cf9cc46a62f1d38b3142008723acdccd12f3f93e225770e00c26eafd5efdae63",
                "rare_sightings", "f81f95d1690b3c4962a878cee9595dc15146a4680729c3215a4134b15c16bdd2",
                "imported_v2", "marker").entrySet()) {
            var archive = file(row.getKey());
            assertEquals(Set.of("criteria"),archive.keySet());
            var criteria = archive.getAsJsonObject("criteria");
            for (var key : criteria.keySet())
                assertEquals("minecraft:impossible",criteria.getAsJsonObject(key).get("trigger").getAsString());
            if (row.getValue().equals("marker")) assertEquals(Set.of("imported"),criteria.keySet());
            else {
                var names = String.join("\n", new TreeSet<>(criteria.keySet())).getBytes(StandardCharsets.UTF_8);
                assertEquals(row.getValue(), HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(names)));
            }
        }
        assertEquals(Set.of("first"),file("one_in_a_thousand").getAsJsonObject("criteria").keySet());
        assertTrue(WildlifeMigration.matches(WildlifeMorphs.forms(),
                file("field_guide_v2").getAsJsonObject("criteria").keySet(),
                file("rare_sightings_v2").getAsJsonObject("criteria").keySet()));
    }

    @Test void copyNamedFormsAndRetiredSyntheticAliasesWithoutInventingNewMorphs() throws Exception {
        var common = loaded("field_guide", "minecraft_wolf.pale", FIRST, "minecraft_pig.warm", LATER,
                "minecraft_bee.warm", LATER, "minecraft_bee.pale", FIRST, "beaver.base", FIRST,
                "beaver.warm", LATER, "minecraft_cat.tabby", LATER);
        var rare = loaded("rare_sightings");
        var catalog = Map.of("minecraft_wolf",List.of("pale","snowy"), "minecraft_pig",List.of("temperate","warm","cold"),
                "minecraft_bee",List.of("base","real_a","real_b","shiny"), "beaver",List.of("base","warm","shiny"),
                "minecraft_cat",List.of("tabby","black","white"));
        var old = Locations.EMPTY.first("minecraft_bee.warm",HOME).first("minecraft_bee.pale",FAR);
        var plan = WildlifeMigration.plan(common,rare,catalog,old,Set.of());
        assertEquals(Set.of("minecraft_wolf.pale","minecraft_pig.warm","minecraft_bee.base","beaver.base",
                "beaver.warm","minecraft_cat.tabby"),plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(FAR,plan.places().positions().get("minecraft_bee.base"));
        assertEquals(HOME,plan.places().positions().get("minecraft_bee.warm"));
        assertFalse(plan.places().positions().containsKey("beaver.base"));
        assertSame(plan.places(),WildlifeMigration.plan(common,rare,catalog,plan.places(),Set.of()).places());
        var known = old.first("minecraft_bee.base",HOME);
        assertSame(known,WildlifeMigration.plan(common,rare,catalog,known,Set.of()).places());
    }

    @Test void oldMuleSightingsNeverCountAsSpottedBlankets() throws Exception {
        String base = "minecraft_mule.base", blanket = "minecraft_mule.real_a";
        var old = Locations.EMPTY.first("minecraft_mule.pale", HOME).first("minecraft_mule.shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", "minecraft_mule.pale", FIRST),
                loaded("rare_sightings", "minecraft_mule", LATER), WildlifeMorphs.forms(), old,
                WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(base), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(HOME, plan.places().positions().get(base));
        assertFalse(plan.places().positions().containsKey(blanket));
        var book = loaded("field_guide_v2", base, FIRST);
        assertTrue(book.getCriterion(base).isDone());
        assertFalse(book.getCriterion(blanket).isDone());
        assertTrue(loaded("field_guide_v2", base, FIRST, blanket, LATER).getCriterion(blanket).isDone());
    }

    @Test void nativeTurtleAndRetiredTintsGrantOnlyTheOriginalPage() throws Exception {
        String base = "minecraft_turtle.base", shell = "minecraft_turtle.real_a";
        var old = Locations.EMPTY.first("minecraft_turtle.warm", HOME).first("minecraft_turtle.shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", "minecraft_turtle.warm", FIRST,
                        "minecraft_turtle.pale", LATER), loaded("rare_sightings", "minecraft_turtle", LATER),
                WildlifeMorphs.forms(), old, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(base), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(HOME, plan.places().positions().get(base));
        assertFalse(plan.places().positions().containsKey(shell));
        var book = loaded("field_guide_v2", base, FIRST);
        assertTrue(book.getCriterion(base).isDone());
        assertFalse(book.getCriterion(shell).isDone());
        assertTrue(loaded("field_guide_v2", base, FIRST, shell, LATER).getCriterion(shell).isDone());
    }

    @Test void nativeFrogRecordsAndRetiredTintNeverCountAsTheMask() throws Exception {
        String mask = "minecraft_frog.real_a";
        for (String climate : List.of("temperate", "warm", "cold")) {
            String key = "minecraft_frog." + climate;
            var old = Locations.EMPTY.first(key, HOME).first("minecraft_frog.shiny", FAR);
            var plan = WildlifeMigration.plan(loaded("field_guide", key, FIRST),
                    loaded("rare_sightings", "minecraft_frog", LATER), WildlifeMorphs.forms(),
                    old, WildlifeMigration.WITHHELD_RARE);
            assertEquals(Set.of(key), plan.ordinary());
            assertTrue(plan.rare().isEmpty());
            assertEquals(old, plan.places());
            var book = loaded("field_guide_v2", key, FIRST);
            assertTrue(book.getCriterion(key).isDone());
            assertFalse(book.getCriterion(mask).isDone());
            assertTrue(loaded("field_guide_v2", key, FIRST, mask, LATER).getCriterion(mask).isDone());
        }
    }

    @Test void brownAndRetiredHorseTintDoNotDiscoverBayDun() throws Exception {
        String brown = "minecraft_horse.brown", dun = "minecraft_horse.real_a";
        var places = Locations.EMPTY.first(brown, HOME).first("minecraft_horse.shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", brown, FIRST),
                loaded("rare_sightings", "minecraft_horse", LATER), WildlifeMorphs.forms(),
                places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(brown), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(places, plan.places());
        var book = loaded("field_guide_v2", brown, FIRST);
        assertTrue(book.getCriterion(brown).isDone());
        assertFalse(book.getCriterion(dun).isDone());
    }

    @Test void oldVanillaTintDoesNotDiscoverANewFieldMarkOrClaimItsPin() throws Exception {
        var old = loaded("rare_sightings", "minecraft_fox", FIRST, "minecraft_cat", FIRST,
                "minecraft_cow", FIRST, "minecraft_dolphin", FIRST, "minecraft_bat", FIRST,
                "minecraft_camel", FIRST, "minecraft_ocelot", FIRST, "beaver", FIRST);
        var archive = Locations.EMPTY.first("minecraft_fox.shiny", HOME);
        var plan = WildlifeMigration.plan(loaded("field_guide", "minecraft_fox.snow", FIRST),
                old, WildlifeMorphs.forms(), archive, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of("beaver"), plan.rare());
        assertEquals(Set.of("minecraft_fox.snow", "minecraft_bat.base", "minecraft_camel.base",
                "minecraft_dolphin.base", "minecraft_ocelot.base"), plan.ordinary());
        assertTrue(old.getCriterion("minecraft_fox").isDone());
        String fresh = WildlifeMigration.locationKey("minecraft_fox.shiny");
        assertFalse(plan.places().positions().containsKey(fresh));
        var seen = plan.places().first(fresh, FAR);
        assertEquals(HOME, seen.positions().get("minecraft_fox.shiny"));
        assertEquals(FAR, seen.positions().get(fresh));
        assertEquals("beaver.shiny", WildlifeMigration.locationKey("beaver.shiny"));
    }

    @Test void aRetiredRareHasNoPowerToChooseANativeCoat() throws Exception {
        var common = loaded("field_guide");
        var rare = loaded("rare_sightings","minecraft_axolotl",FIRST,"minecraft_cat",LATER,
                "minecraft_bee",FIRST,"beaver",FIRST,"river_otter",LATER,"lizard",FIRST);
        var places = Locations.EMPTY.first("minecraft_axolotl.shiny",HOME).first("minecraft_bee.shiny",FAR);
        var catalog = Map.of("minecraft_axolotl",List.of("lucy","gold","blue","shiny"),
                "minecraft_cat",List.of("tabby","white"), "minecraft_bee",List.of("base","real_a","shiny"),
                "beaver",List.of("base"), "river_otter",List.of("base","shiny"),
                "lizard",List.of("base","sandy"));
        var withheld = Set.of("minecraft_bee","minecraft_axolotl");
        var plan = WildlifeMigration.plan(common,rare,catalog,places,withheld);
        assertEquals(Set.of("minecraft_bee.base","beaver.base"),plan.ordinary());
        assertEquals(Set.of("river_otter"),plan.rare());
        assertEquals(FAR,plan.places().positions().get("minecraft_bee.base"));
        assertEquals(HOME,plan.places().positions().get("minecraft_axolotl.shiny"));
        assertTrue(rare.getCriterion("minecraft_axolotl").isDone());
        String active = WildlifeMigration.locationKey("minecraft_axolotl.shiny",withheld);
        assertFalse(plan.places().positions().containsKey(active));
        var rediscovered = plan.places().first(active,FAR);
        assertEquals(HOME,rediscovered.positions().get("minecraft_axolotl.shiny"));
        assertEquals(FAR,rediscovered.positions().get(active));
        assertEquals("river_otter.shiny",WildlifeMigration.locationKey("river_otter.shiny",withheld));
    }

    @Test void locationsAloneNeverGrantOrRestoreRevokedSightings() throws Exception {
        var ordinary = loaded("field_guide","minecraft_bee.pale",FIRST);
        var rare = loaded("rare_sightings","river_otter",LATER);
        var catalog = Map.of("minecraft_bee",List.of("base"),"river_otter",List.of("base","shiny"));
        var pins = Locations.EMPTY.first("minecraft_bee.pale",HOME).first("river_otter.shiny",FAR);
        assertTrue(ordinary.revokeProgress("minecraft_bee.pale"));
        assertTrue(rare.revokeProgress("river_otter"));
        var plan = WildlifeMigration.plan(ordinary,rare,catalog,pins,Set.of());
        assertTrue(plan.ordinary().isEmpty());
        assertTrue(plan.rare().isEmpty());
        assertSame(pins,plan.places());
        assertFalse(WildlifeMigration.matches(catalog,Set.of("minecraft_bee.base"),Set.of("river_otter")));
        assertFalse(WildlifeMigration.matches(catalog,Set.of("minecraft_bee.base","river_otter.base"),Set.of("beaver")));
    }

    @Test void reusedOrdinaryKeysPreserveHistoryWithoutDiscoveringTheNewMark() throws Exception {
        var old = loaded("field_guide", "american_pika.warm", FIRST, "capybara.pale", LATER,
                "minecraft_wolf.pale", FIRST, "minecraft_cow.warm", LATER);
        var rare = loaded("rare_sightings","anaconda",FIRST,"beaver",LATER);
        var pins = Locations.EMPTY.first("american_pika.warm",HOME).first("capybara.pale",FAR)
                .first("capybara.base",HOME).first("anaconda.shiny",FAR);
        var withheld = Set.of("anaconda");
        var plan = WildlifeMigration.plan(old,rare,WildlifeMorphs.forms(),pins,withheld);
        assertEquals(Set.of("american_pika.base","capybara.base","minecraft_wolf.pale","minecraft_cow.warm"),
                plan.ordinary());
        assertEquals(Set.of("beaver"),plan.rare());
        assertTrue(old.getCriterion("american_pika.warm").isDone());
        assertTrue(rare.getCriterion("anaconda").isDone());
        assertEquals(HOME,plan.places().positions().get("american_pika.base"));
        assertEquals(HOME,plan.places().positions().get("capybara.base"));
        assertEquals(FAR,plan.places().positions().get("capybara.pale"));
        assertEquals(FAR,plan.places().positions().get("anaconda.shiny"));
        assertFalse(plan.places().positions().containsKey(WildlifeMigration.locationKey("anaconda.shiny",withheld)));
    }

    @Test void aReusedOrdinaryKeyWithoutCreditGetsItsOwnFirstPin() throws Exception {
        String key = "american_pika.warm";
        var old = Locations.EMPTY.first(key,HOME);
        var plan = WildlifeMigration.plan(loaded("field_guide"),loaded("rare_sightings"),
                WildlifeMorphs.forms(),old,Set.of());
        assertTrue(plan.ordinary().isEmpty());
        assertSame(old,plan.places());
        assertEquals("",old.row(key,true).dimension(),"no inherited location even when earned without a pin");
        var observed = old.first(WildlifeMigration.locationKey(key),FAR);
        var encoded = Locations.CODEC.encodeStart(JsonOps.INSTANCE,observed).getOrThrow();
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow();
        assertEquals(HOME,restored.positions().get(key));
        assertEquals(new WildlifePages.Row(key,true,"minecraft:the_nether",-5,33),restored.row(key,true));
        assertEquals(new WildlifePages.Row(key,false,"",0,0),restored.row(key,false));
        assertSame(restored,restored.first(WildlifeMigration.locationKey(key),HOME));
        assertEquals("minecraft_wolf.pale",WildlifeMigration.locationKey("minecraft_wolf.pale"));
        assertEquals("minecraft_cow.warm",WildlifeMigration.locationKey("minecraft_cow.warm"));
    }

    @Test void legacyLobsterNamesRemainLoadableAndShareOneDiscovery() throws Exception {
        var source = net.minecraft.util.RandomSource.create(1742);
        for (int i=0; i<48; i++) assertSame(SquatLobsterVariant.IVORY,SquatLobsterVariant.pick(source));
        assertSame(SquatLobsterVariant.PEARL,SquatLobsterVariant.byId(1));
        assertSame(SquatLobsterVariant.BANDED,SquatLobsterVariant.byName("BANDED"));
        var history = loaded("field_guide","squat_lobster.banded",LATER,"squat_lobster.pearl",FIRST);
        var places = Locations.EMPTY.first("squat_lobster.pearl",FAR).first("squat_lobster.banded",HOME);
        var plan = WildlifeMigration.plan(history, loaded("rare_sightings"), WildlifeMorphs.forms(), places,
                WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of("squat_lobster.ivory"),plan.ordinary());
        assertEquals(FAR,plan.places().positions().get("squat_lobster.ivory"));
        assertEquals(HOME,plan.places().positions().get("squat_lobster.banded"));
        assertEquals(FAR,plan.places().positions().get("squat_lobster.pearl"));
    }
}
