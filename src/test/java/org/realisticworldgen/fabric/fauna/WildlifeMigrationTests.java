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

    @Test void broadBarNeedsItsOwnWitnessEvenWithTheOldRareAndKobPin() throws Exception {
        var id = "minecraft_tropical_fish";
        String kob = id + ".kob", bar = id + ".real_a";
        var places = Locations.EMPTY.first(kob, HOME).first(id + ".shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", kob, FIRST),
                loaded("rare_sightings", id, LATER), WildlifeMorphs.forms(), places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(kob), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(places, plan.places());
        assertFalse(file("rare_sightings_v2").getAsJsonObject("criteria").has(id));
        var active = loaded("field_guide_v2", kob, FIRST);
        assertTrue(active.getCriterion(kob).isDone());
        assertFalse(active.getCriterion(bar).isDone());
        var later = loaded("field_guide_v2", bar, LATER);
        assertTrue(later.getCriterion(bar).isDone());
        assertFalse(later.getCriterion(kob).isDone());
    }

    @Test void brownTraderAndDomesticLlamaDoNotUnlockOneAnothersFieldMarks() throws Exception {
        String brown = "minecraft_trader_llama.brown", mask = "minecraft_trader_llama.real_a";
        String domestic = "minecraft_llama.real_a";
        var places = Locations.EMPTY.first(brown, HOME);
        var plan = WildlifeMigration.plan(loaded("field_guide", brown, FIRST),
                loaded("rare_sightings", "minecraft_trader_llama", LATER), WildlifeMorphs.forms(),
                places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(brown), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(places, plan.places());
        for (var seen : List.of(brown, mask, domestic)) {
            var progress = loaded("field_guide_v2", seen, LATER);
            for (var key : List.of(brown, mask, domestic)) {
                assertEquals(seen.equals(key), progress.getCriterion(key).isDone(), seen + " vs " + key);
            }
        }
    }

    @Test void aSableFieldMarkNeedsItsOwnSighting() throws IOException {
        assertNewMarkNeedsSighting("sable");
    }

    @Test void catfishImportsKeepPiebaldAndDoNotRevealSpots() throws IOException {
        assertNewMarkNeedsSighting("catfish");
    }

    @Test void reefSharkRecordsDoNotRevealTheDorsalCapOrReplacePiebald() throws IOException {
        assertNewMarkNeedsSighting("reef_shark");
    }

    @Test void brookTroutRecordsDoNotRevealMarblingOrReplaceAurora() throws IOException {
        assertNewMarkNeedsSighting("brook_trout");
    }

    private static void assertNewMarkNeedsSighting(String id) throws IOException {
        String stripe = id + ".field_a";
        var rare = loaded("rare_sightings_v2", id, LATER);
        var guide = loaded("field_guide_v2", id + ".base", FIRST);
        var places = Locations.EMPTY.first(id + ".base", HOME).first(id + ".shiny", FAR);
        assertTrue(guide.getCriterion(id + ".base").isDone());
        assertFalse(guide.getCriterion(stripe).isDone());
        assertTrue(guide.grantProgress(stripe));
        assertTrue(rare.getCriterion(id).isDone());
        var oldForms = new java.util.HashMap<>(WildlifeMorphs.forms());
        oldForms.put(id, List.of("base", "shiny"));
        var common = loaded("field_guide", id + ".warm", FIRST, id + ".pale", LATER);
        var prior = loaded("rare_sightings", id, FIRST);
        var oldPlan = WildlifeMigration.plan(common, prior, oldForms, places, WildlifeMigration.WITHHELD_RARE);
        var plan = WildlifeMigration.plan(common, prior, WildlifeMorphs.forms(), places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(oldPlan, plan);
        assertFalse(plan.ordinary().contains(stripe));
        assertFalse(plan.places().positions().containsKey(stripe));
    }

    @Test void addingTraderSpotsCannotImportAnotherMarkOrItsPin() throws Exception {
        String id = "minecraft_trader_llama", brown = id + ".brown", mask = id + ".real_a", spots = id + ".real_b";
        String domestic = "minecraft_llama.real_b";
        var projected = new java.util.HashMap<>(WildlifeMorphs.forms());
        projected.put(id, List.of("creamy", "white", "brown", "gray", "real_a", "real_b"));
        var places = Locations.EMPTY.first(mask, HOME).first(domestic, FAR).first(id + ".shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", brown, FIRST),
                loaded("rare_sightings", id, LATER), projected, places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(brown), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(places, plan.places());
        var progress = loaded("field_guide_v2", brown, FIRST, mask, LATER, domestic, FIRST);
        var keys = new TreeSet<>(file("field_guide_v2").getAsJsonObject("criteria").keySet());
        assertEquals(WildlifeMorphs.forms().get(id).contains("real_b"), keys.contains(spots),
                "trader catalog and v2 criterion must ship together");
        keys.remove(spots);
        progress.update(AdvancementRequirements.allOf(keys));
        keys.add(spots);
        progress.update(AdvancementRequirements.allOf(keys));
        for (String key : List.of(brown, mask, domestic)) assertTrue(progress.getCriterion(key).isDone());
        assertFalse(progress.getCriterion(spots).isDone());
        assertFalse(places.positions().containsKey(spots));
        assertTrue(progress.grantProgress(spots));
        var discovered = places.first(spots, HOME);
        assertEquals(HOME, discovered.positions().get(spots));
        assertEquals(FAR, discovered.positions().get(domestic));
    }

    @Test void retiredDeerTintsCannotAwardOrPinTheNewStripe() throws Exception {
        String stripe = "red_deer.field_a", base = "red_deer.base";
        for (String old : java.util.List.of("red_deer.warm", "red_deer.pale")) {
            var plan = WildlifeMigration.plan(loaded("field_guide", old, FIRST),
                    loaded("rare_sightings"), WildlifeMorphs.forms(), Locations.EMPTY.first(old, HOME),
                    WildlifeMigration.WITHHELD_RARE);
            assertEquals(Set.of(base), plan.ordinary());
            assertEquals(HOME, plan.places().positions().get(base));
            assertFalse(plan.places().positions().containsKey(stripe));
        }
        var current = loaded("field_guide_v2", base, FIRST);
        assertTrue(current.getCriterion(base).isDone());
        assertFalse(current.getCriterion(stripe).isDone());
        assertTrue(loaded("rare_sightings_v2", "red_deer", FIRST).getCriterion("red_deer").isDone());
    }

    @Test void priorCalfAndAdultRecordsDoNotSupplyNewFieldCriteria() throws IOException {
        for (String id : List.of("minecraft_camel", "minecraft_dolphin")) {
            String base = id + ".base", field = id + ".real_a";
            var guide = loaded("field_guide_v2", base, FIRST);
            var rare = loaded("rare_sightings_v2", id, LATER);
            var pin = WildlifeMigration.locationKey(id + ".shiny");
            var places = Locations.EMPTY.first(base, HOME).first(pin, FAR);
            assertTrue(guide.getCriterion(base).isDone());
            assertFalse(guide.getCriterion(field).isDone());
            assertFalse(places.positions().containsKey(field));
            assertTrue(guide.grantProgress(field));
            assertTrue(rare.getCriterion(id).isDone());
            var rareRow = places.row(id + ".shiny", rare.getCriterion(id).isDone());
            assertEquals(new WildlifePages.Row(id + ".shiny", true, FAR.dimension().toString(), FAR.x(), FAR.z()), rareRow);
            assertEquals(Locations.EMPTY.row(field, false), places.row(field, false));
            var updated = places.first(field, FAR);
            assertEquals(HOME, updated.positions().get(base));
            assertEquals(FAR, updated.positions().get(pin));
            assertEquals(FAR, updated.positions().get(field));
        }
    }

    @Test void historicPandasDoNotRevealCheeksOrDonateTheirLocations() throws Exception {
        String face = "minecraft_panda.normal", brown = "minecraft_panda.brown", swept = "minecraft_panda.real_a";
        var places = Locations.EMPTY.first(face, HOME).first("minecraft_panda.shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", face, FIRST, brown, LATER),
                loaded("rare_sightings", "minecraft_panda", FIRST), WildlifeMorphs.forms(),
                places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(face, brown), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(places, plan.places());
        var old = loaded("field_guide_v2", face, FIRST, brown, LATER);
        assertFalse(old.getCriterion(swept).isDone());
        assertTrue(old.grantProgress(swept));
        var updated = places.first(swept, FAR);
        assertEquals(HOME, updated.positions().get(face));
        assertEquals(FAR, updated.positions().get(swept));
        assertEquals(Locations.EMPTY.row(swept, false), updated.row(swept, false));
    }

    @Test void olderRedBlueAndRetiredParrotRecordsNeverUnlockGreenTips() throws Exception {
        String nativeKey = "minecraft_parrot.red_blue", tips = "minecraft_parrot.real_a";
        var places = Locations.EMPTY.first(nativeKey, HOME).first("minecraft_parrot.shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", nativeKey, FIRST),
                loaded("rare_sightings", "minecraft_parrot", LATER), WildlifeMorphs.forms(),
                places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(nativeKey), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(places, plan.places());
        var old = loaded("field_guide_v2", nativeKey, FIRST);
        assertTrue(old.getCriterion(nativeKey).isDone());
        assertFalse(old.getCriterion(tips).isDone());
        var found = loaded("field_guide_v2", tips, LATER);
        assertTrue(found.getCriterion(tips).isDone());
        assertFalse(found.getCriterion(nativeKey).isDone());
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

    @Test void oldBeeSightingsKeepTheOriginalPageAndLeaveSideSpotsUndiscovered() throws Exception {
        String base = "minecraft_bee.base", spots = "minecraft_bee.real_a";
        var places = Locations.EMPTY.first("minecraft_bee.pale", HOME).first("minecraft_bee.shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", "minecraft_bee.pale", FIRST,
                        "minecraft_bee.warm", LATER), loaded("rare_sightings", "minecraft_bee", LATER),
                WildlifeMorphs.forms(), places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(base), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(HOME, plan.places().positions().get(base));
        assertFalse(plan.places().positions().containsKey(spots));
        var book = loaded("field_guide_v2", base, FIRST);
        assertTrue(book.getCriterion(base).isDone());
        assertFalse(book.getCriterion(spots).isDone());
        assertTrue(loaded("field_guide_v2", base, FIRST, spots, LATER).getCriterion(spots).isDone());
    }

    @Test void oldNautilusSightingsCannotRevealShortBands() throws Exception {
        String base = "minecraft_nautilus.base", bands = "minecraft_nautilus.real_a";
        var old = Locations.EMPTY.first("minecraft_nautilus.warm", HOME).first("minecraft_nautilus.shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", "minecraft_nautilus.warm", FIRST,
                        "minecraft_nautilus.pale", LATER), loaded("rare_sightings", "minecraft_nautilus", LATER),
                WildlifeMorphs.forms(), old, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(base), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(HOME, plan.places().positions().get(base));
        assertFalse(plan.places().positions().containsKey(bands));
        var progress = loaded("field_guide_v2", base, FIRST);
        assertTrue(progress.getCriterion(base).isDone());
        assertFalse(progress.getCriterion(bands).isDone());
        assertTrue(loaded("field_guide_v2", base, FIRST, bands, LATER).getCriterion(bands).isDone());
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

    @Test void brownAndRetiredHorseTintDoNotDiscoverDunOrRoan() throws Exception {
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
        String roan = "minecraft_horse.real_b";
        assertFalse(book.getCriterion(roan).isDone());
        var kept = loaded("field_guide_v2", brown, FIRST, dun, LATER);
        assertTrue(kept.getCriterion(brown).isDone());
        assertTrue(kept.getCriterion(dun).isDone());
        assertFalse(kept.getCriterion(roan).isDone());
        var newFind = loaded("field_guide_v2", roan, LATER);
        assertTrue(newFind.getCriterion(roan).isDone());
        assertFalse(newFind.getCriterion(dun).isDone());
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

    @Test void manedWolfHistoryKeepsDarkThroatWithoutInventingStockings() throws Exception {
        String id = "maned_wolf", field = id + ".field_a", base = id + ".base";
        for (String key : List.of(base, id + ".warm", id + ".pale")) {
            var places = Locations.EMPTY.first(key, HOME).first(id + ".shiny", FAR);
            var imported = WildlifeMigration.plan(loaded("field_guide", key, FIRST),
                    loaded("rare_sightings", id, LATER), WildlifeMorphs.forms(), places,
                    WildlifeMigration.WITHHELD_RARE);
            assertEquals(Set.of(id), imported.rare());
            assertEquals(Set.of(base), imported.ordinary());
            assertEquals(HOME, imported.places().positions().get(base));
            assertEquals(FAR, imported.places().positions().get(id + ".shiny"));
            assertFalse(imported.places().positions().containsKey(field));
        }
        assertFalse(loaded("field_guide_v2", base, FIRST).getCriterion(field).isDone());
        assertTrue(loaded("field_guide_v2", field, FIRST).getCriterion(field).isDone());
        assertFalse(loaded("field_guide_v2", field, FIRST).getCriterion(base).isDone());
        assertTrue(loaded("rare_sightings_v2", id, FIRST).getCriterion(id).isDone());
    }

    @Test void rhinoFoldNeedsOneNewSightingAndKeepsItsFirstLocation() throws Exception {
        checkFreshEntry("white_rhinoceros");
        checkRetiredSlots("white_rhinoceros");
        String base = "white_rhinoceros.base", fold = "white_rhinoceros.field_a";
        assertFalse(file("rare_sightings_v2").getAsJsonObject("criteria").has("white_rhinoceros"));
        var progress = loaded("field_guide_v2", base, FIRST);
        var original = progress.getCriterion(base).getObtained();
        assertFalse(progress.getCriterion(fold).isDone());
        assertTrue(progress.grantProgress(fold));
        assertFalse(progress.grantProgress(fold));
        var encoded = AdvancementProgress.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow();
        var saved = AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        saved.update(AdvancementRequirements.allOf(file("field_guide_v2").getAsJsonObject("criteria").keySet()));
        assertFalse(saved.grantProgress(fold));
        assertEquals(original, saved.getCriterion(base).getObtained());
        assertTrue(saved.getCriterion(fold).isDone());
        var pins = Locations.EMPTY.first(base, HOME).first(fold, FAR);
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE,
                Locations.CODEC.encodeStart(JsonOps.INSTANCE, pins).getOrThrow()).getOrThrow();
        assertSame(restored, restored.first(fold, HOME));
        assertEquals(FAR.dimension().toString(), restored.row(fold, true).dimension());
        assertEquals(HOME.dimension().toString(), restored.row(base, true).dimension());
    }

    @Test void bisonCapeNeedsOneNewSightingAndKeepsItsFirstLocation() throws Exception {
        checkFreshEntry("bison");
        checkRetiredSlots("bison");
        String base = "bison.base", cape = "bison.field_a";
        assertFalse(file("rare_sightings_v2").getAsJsonObject("criteria").has("bison"));
        var progress = loaded("field_guide_v2", base, FIRST);
        var original = progress.getCriterion(base).getObtained();
        assertFalse(progress.getCriterion(cape).isDone());
        assertTrue(progress.grantProgress(cape));
        assertFalse(progress.grantProgress(cape));
        var encoded = AdvancementProgress.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow();
        var saved = AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        saved.update(AdvancementRequirements.allOf(file("field_guide_v2").getAsJsonObject("criteria").keySet()));
        assertFalse(saved.grantProgress(cape));
        assertEquals(original, saved.getCriterion(base).getObtained());
        assertTrue(saved.getCriterion(cape).isDone());
        var pins = Locations.EMPTY.first(base, HOME).first(cape, FAR);
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE,
                Locations.CODEC.encodeStart(JsonOps.INSTANCE, pins).getOrThrow()).getOrThrow();
        assertSame(restored, restored.first(cape, HOME));
        assertEquals(FAR.dimension().toString(), restored.row(cape, true).dimension());
        assertEquals(HOME.dimension().toString(), restored.row(base, true).dimension());
    }

    @Test void moleStreakNeedsOneNewSightingAndKeepsItsFirstLocation() throws Exception {
        checkFreshEntry("mole");
        checkRetiredSlots("mole");
        String base = "mole.base", streak = "mole.field_a";
        assertFalse(file("rare_sightings_v2").getAsJsonObject("criteria").has("mole"));
        var progress = loaded("field_guide_v2", base, FIRST);
        var original = progress.getCriterion(base).getObtained();
        assertFalse(progress.getCriterion(streak).isDone());
        assertTrue(progress.grantProgress(streak));
        assertFalse(progress.grantProgress(streak));
        var encoded = AdvancementProgress.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow();
        var saved = AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        saved.update(AdvancementRequirements.allOf(file("field_guide_v2").getAsJsonObject("criteria").keySet()));
        assertFalse(saved.grantProgress(streak));
        assertEquals(original, saved.getCriterion(base).getObtained());
        assertTrue(saved.getCriterion(streak).isDone());
        var pins = Locations.EMPTY.first(base, HOME).first(streak, FAR);
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE,
                Locations.CODEC.encodeStart(JsonOps.INSTANCE, pins).getOrThrow()).getOrThrow();
        assertSame(restored, restored.first(streak, HOME));
        assertEquals(FAR.dimension().toString(), restored.row(streak, true).dimension());
        assertEquals(HOME.dimension().toString(), restored.row(base, true).dimension());
    }

    @Test void snowshoeHareBlazeNeedsOneNewSightingAndKeepsItsFirstLocation() throws Exception {
        checkFreshEntry("snowshoe_hare");
        checkRetiredSlots("snowshoe_hare");
        String base = "snowshoe_hare.base", blaze = "snowshoe_hare.field_a";
        assertFalse(file("rare_sightings_v2").getAsJsonObject("criteria").has("snowshoe_hare"));
        var progress = loaded("field_guide_v2", base, FIRST);
        var original = progress.getCriterion(base).getObtained();
        assertFalse(progress.getCriterion(blaze).isDone());
        assertTrue(progress.grantProgress(blaze));
        assertFalse(progress.grantProgress(blaze));
        var encoded = AdvancementProgress.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow();
        var saved = AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        saved.update(AdvancementRequirements.allOf(file("field_guide_v2").getAsJsonObject("criteria").keySet()));
        assertFalse(saved.grantProgress(blaze));
        assertEquals(original, saved.getCriterion(base).getObtained());
        assertTrue(saved.getCriterion(blaze).isDone());
        var pins = Locations.EMPTY.first(base, HOME).first(blaze, FAR);
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE,
                Locations.CODEC.encodeStart(JsonOps.INSTANCE, pins).getOrThrow()).getOrThrow();
        assertSame(restored, restored.first(blaze, HOME));
        assertEquals(FAR.dimension().toString(), restored.row(blaze, true).dimension());
        assertEquals(HOME.dimension().toString(), restored.row(base, true).dimension());
    }

    @Test void kangarooBandsNeedOneNewSightingAndKeepsItsFirstLocation() throws Exception {
        checkFreshEntry("red_kangaroo");
        checkRetiredSlots("red_kangaroo");
        String base = "red_kangaroo.base", bands = "red_kangaroo.field_a";
        assertFalse(file("rare_sightings_v2").getAsJsonObject("criteria").has("red_kangaroo"));
        var progress = loaded("field_guide_v2", base, FIRST);
        var original = progress.getCriterion(base).getObtained();
        assertFalse(progress.getCriterion(bands).isDone());
        assertTrue(progress.grantProgress(bands));
        assertFalse(progress.grantProgress(bands));
        var encoded = AdvancementProgress.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow();
        var saved = AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        saved.update(AdvancementRequirements.allOf(file("field_guide_v2").getAsJsonObject("criteria").keySet()));
        assertFalse(saved.grantProgress(bands));
        assertEquals(original, saved.getCriterion(base).getObtained());
        assertTrue(saved.getCriterion(bands).isDone());
        var pins = Locations.EMPTY.first(base, HOME).first(bands, FAR);
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE,
                Locations.CODEC.encodeStart(JsonOps.INSTANCE, pins).getOrThrow()).getOrThrow();
        assertSame(restored, restored.first(bands, HOME));
        assertEquals(FAR.dimension().toString(), restored.row(bands, true).dimension());
        assertEquals(HOME.dimension().toString(), restored.row(base, true).dimension());
    }

    @Test void albatrossWedgeNeedsOneNewSightingAndKeepsItsFirstLocation() throws Exception {
        checkFreshEntry("wandering_albatross");
        checkRetiredSlots("wandering_albatross");
        String base = "wandering_albatross.base", wedge = "wandering_albatross.field_a";
        assertFalse(file("rare_sightings_v2").getAsJsonObject("criteria").has("wandering_albatross"));
        var progress = loaded("field_guide_v2", base, FIRST);
        var original = progress.getCriterion(base).getObtained();
        assertFalse(progress.getCriterion(wedge).isDone());
        assertTrue(progress.grantProgress(wedge));
        assertFalse(progress.grantProgress(wedge));
        var encoded = AdvancementProgress.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow();
        var saved = AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        saved.update(AdvancementRequirements.allOf(file("field_guide_v2").getAsJsonObject("criteria").keySet()));
        assertFalse(saved.grantProgress(wedge));
        assertEquals(original, saved.getCriterion(base).getObtained());
        assertTrue(saved.getCriterion(wedge).isDone());
        var pins = Locations.EMPTY.first(base, HOME).first(wedge, FAR);
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE,
                Locations.CODEC.encodeStart(JsonOps.INSTANCE, pins).getOrThrow()).getOrThrow();
        assertSame(restored, restored.first(wedge, HOME));
        assertEquals(FAR.dimension().toString(), restored.row(wedge, true).dimension());
        assertEquals(HOME.dimension().toString(), restored.row(base, true).dimension());
    }

    @Test void archivedZebraColorsDoNotUnlockTheNewFork() throws Exception {
        String fork = "plains_zebra.field_a", base = "plains_zebra.base", old = "plains_zebra.pale";
        var plan = WildlifeMigration.plan(loaded("field_guide", old, FIRST),
                loaded("rare_sightings"), WildlifeMorphs.forms(), Locations.EMPTY.first(old, HOME),
                WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(base), plan.ordinary());
        assertEquals(HOME, plan.places().positions().get(base));
        assertFalse(plan.places().positions().containsKey(fork));
        var current = loaded("field_guide_v2", base, FIRST, "plains_zebra.warm", LATER);
        assertTrue(current.getCriterion("plains_zebra.warm").isDone());
        assertFalse(current.getCriterion(fork).isDone());
        assertTrue(loaded("rare_sightings_v2", "plains_zebra", FIRST).getCriterion("plains_zebra").isDone());
    }

    @Test void splitStripesNeedTheirOwnSightingAndKeepBothNativeTigerCredits() throws Exception {
        String jungle = "tiger.jungle", taiga = "tiger.taiga", split = "tiger.field_a";
        var places = Locations.EMPTY.first(taiga, HOME).first("tiger.shiny", FAR);
        var plan = WildlifeMigration.plan(loaded("field_guide", taiga, FIRST, jungle, LATER),
                loaded("rare_sightings", "tiger", FIRST), WildlifeMorphs.forms(),
                places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(taiga, jungle), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(places, plan.places());
        var book = loaded("field_guide_v2", taiga, FIRST, jungle, LATER);
        assertTrue(book.getCriterion(jungle).isDone() && book.getCriterion(taiga).isDone());
        assertFalse(book.getCriterion(split).isDone());
        assertTrue(loaded("rare_sightings_v2", "tiger", FIRST).getCriterion("tiger").isDone());
        var observed = loaded("field_guide_v2", split, FIRST);
        assertTrue(observed.getCriterion(split).isDone());
        assertFalse(observed.getCriterion(jungle).isDone());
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

    @Test void freshFieldEntriesKeepTheFormerShinySightingAtBaseOnly() throws Exception {
        for (String id : List.of("hedgehog", "superb_lyrebird", "desert_tortoise", "dwarf_chameleon", "red_panda", "spotted_garden_eel", "ocean_sunfish", "gharial", "snowy_owl", "bearded_vulture", "greater_roadrunner", "springbok", "bluegill", "stoat", "burrowing_owl", "ptarmigan", "saiga", "crested_porcupine", "aardvark", "oilbird")) checkFreshEntry(id);
    }

    @Test void oldGemsbokPinsDoNotAwardTheAdultMask() throws Exception {
        checkFreshEntry("gemsbok");
        checkRetiredSlots("gemsbok");
    }

    @Test void oldLionPinsDoNotAwardTheAdultSpots() throws Exception {
        checkFreshEntry("lion");
        checkRetiredSlots("lion");
    }

    @Test void oldGoatSightingsNeverSupplyAStripe() throws Exception {
        checkFreshEntry("mountain_goat");
        checkRetiredSlots("mountain_goat");
    }

    @Test void oldThornyDevilPinsDoNotAwardSplitSaddles() throws Exception {
        checkFreshEntry("thorny_devil");
        checkRetiredSlots("thorny_devil");
    }

    @Test void retiredDuckRecordsDoNotRevealTheBillSaddle() throws Exception {
        checkFreshEntry("duck");
        checkRetiredSlots("duck");
    }

    @Test void retiredShoebillRecordsCannotGrantLinkedSpots() throws Exception {
        checkFreshEntry("shoebill");
        checkRetiredSlots("shoebill");
    }

    @Test void retiredIbexColorsDoNotRevealThePatches() throws Exception {
        checkFreshEntry("ibex");
        checkRetiredSlots("ibex");
    }

    @Test void retiredKomodoRecordsCannotGrantChestBars() throws Exception {
        checkFreshEntry("komodo_dragon");
        checkRetiredSlots("komodo_dragon");
    }

    @Test void retiredBasiliskColorsDoNotRevealTheStripe() throws Exception {
        checkFreshEntry("common_basilisk");
        checkRetiredSlots("common_basilisk");
    }

    @Test void retiredMudskipperColorsDoNotRevealTheSpots() throws Exception {
        checkFreshEntry("mudskipper");
        checkRetiredSlots("mudskipper");
    }

    @Test void retiredOarfishColorsDoNotRevealSlantedBars() throws Exception {
        checkFreshEntry("oarfish");
        checkRetiredSlots("oarfish");
    }

    @Test void retiredElephantColorsDoNotRevealEarVeins() throws Exception {
        checkFreshEntry("elephant");
        checkRetiredSlots("elephant");
    }

    @Test void retiredMantisShrimpColorsDoNotRevealLeopardSpots() throws Exception {
        checkFreshEntry("peacock_mantis_shrimp");
        checkRetiredSlots("peacock_mantis_shrimp");
    }

    @Test void retiredSnowMonkeyColorsDoNotRevealTheTuft() throws Exception {
        checkFreshEntry("snow_monkey");
        checkRetiredSlots("snow_monkey");
    }

    @Test void retiredGlassFrogColorsDoNotRevealTheEyespots() throws Exception {
        checkFreshEntry("glass_frog");
        checkRetiredSlots("glass_frog");
    }

    @Test void retiredGorillaColorsDoNotRevealTheNoseprint() throws Exception {
        checkFreshEntry("gorilla");
        checkRetiredSlots("gorilla");
    }

    @Test void retiredCanaryColorsDoNotRevealTheStreaks() throws Exception {
        checkFreshEntry("canary");
        checkRetiredSlots("canary");
    }

    @Test void retiredSnapperColorsDoNotRevealHeadBlotches() throws Exception {
        checkFreshEntry("alligator_snapping_turtle");
        checkRetiredSlots("alligator_snapping_turtle");
    }

    @Test void oldMarmotPinsDoNotAwardTheAdultMask() throws Exception {
        checkFreshEntry("marmot");
        checkRetiredSlots("marmot");
    }

    @Test void anOldNarwhalColorCannotRevealSpotsOrTwoTusks() throws Exception {
        checkFreshEntry("narwhal");
        checkRetiredSlots("narwhal");
        String key = "narwhal.shiny";
        var history = loaded("rare_sightings", "narwhal", FIRST);
        var plan = WildlifeMigration.plan(loaded("field_guide"), history, WildlifeMorphs.forms(),
                Locations.EMPTY.first(key, HOME), WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of("narwhal.base"), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(HOME, plan.places().positions().get("narwhal.base"));
        assertTrue(history.getCriterion("narwhal").isDone());
        assertEquals("", plan.places().row(key, true).dimension());
        var active = loaded("rare_sightings_v2", "hippo", FIRST);
        assertTrue(active.getCriterion("hippo").isDone());
        assertFalse(active.getCriterion("narwhal").isDone());
        assertTrue(active.grantProgress("narwhal"));
        String fresh = WildlifeMigration.locationKey(key);
        assertEquals("v2:narwhal.shiny", fresh);
        var found = plan.places().first(fresh, FAR);
        var saved = Locations.CODEC.encodeStart(JsonOps.INSTANCE, found).getOrThrow();
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(HOME, restored.positions().get(key));
        assertEquals(FAR, restored.positions().get(fresh));
        assertEquals(new WildlifePages.Row(key, true, FAR.dimension().toString(), FAR.x(), FAR.z()),
                restored.row(key, true));
        assertEquals("", restored.row(key, false).dimension());
    }

    @Test void retiredPlatypusColorsCannotRevealTheMottledBill() throws Exception {
        checkFreshEntry("platypus");
        checkRetiredSlots("platypus");
    }

    @Test void retiredHippoShinyCannotGrantFrecklesOrReuseAnOldPin() throws Exception {
        var old = loaded("rare_sightings", "hippo", FIRST);
        var places = Locations.EMPTY.first("hippo.shiny", HOME);
        var plan = WildlifeMigration.plan(loaded("field_guide"), old, WildlifeMorphs.forms(),
                places, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of("hippo.base"), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(HOME, plan.places().positions().get("hippo.base"));
        assertEquals(HOME, plan.places().positions().get("hippo.shiny"));
        String pin = WildlifeMigration.locationKey("hippo.shiny");
        assertEquals("v2:hippo.shiny", pin);
        assertFalse(plan.places().positions().containsKey(pin));
        var newPlace = plan.places().first(pin, FAR);
        assertEquals(FAR, newPlace.positions().get(pin));
        assertEquals(HOME, newPlace.positions().get("hippo.shiny"));
        assertTrue(loaded("rare_sightings_v2", "hippo", LATER).getCriterion("hippo").isDone());
    }

    @Test void hippoAndReindeerKeepRetiredCriteriaAndPlacesSeparate() throws Exception {
        for (String id : List.of("hippo", "reindeer")) {
            checkFreshEntry(id);
            checkRetiredSlots(id);
        }
    }

    @Test void retiredPupfishEntriesKeepTheirOldPinsWithoutDiscoveringBrokenBars() throws Exception {
        checkFreshEntry("pupfish");
        checkRetiredSlots("pupfish");
    }

    @Test void oldGardenEelColorsCarryOnlyTheirBasePin() throws Exception {
        String id = "spotted_garden_eel";
        for (String color : List.of("warm", "pale")) {
            String old = id+"."+color;
            var plan = WildlifeMigration.plan(loaded("field_guide",old,FIRST),loaded("rare_sightings"),
                    WildlifeMorphs.forms(),Locations.EMPTY.first(old,HOME),WildlifeMigration.WITHHELD_RARE);
            assertEquals(Set.of(id+".base"),plan.ordinary());
            assertEquals(HOME,plan.places().positions().get(id+".base"));
            assertEquals(HOME,plan.places().positions().get(old));
            assertFalse(plan.places().positions().containsKey(id+".field_a"));
        }
    }

    private static void checkFreshEntry(String id) throws Exception {
        String base = id+".base", field = id+".field_a";
        var common = loaded("field_guide");
        var rare = loaded("rare_sightings", id, FIRST);
        var old = Locations.EMPTY.first(id+".shiny",HOME);
        var future = Map.of(id, List.of("base","field_a"));
        assertNull(common.getCriterion(field));
        var before = WildlifeMigration.plan(common,rare,Map.of(id,List.of("base")),old,Set.of());
        var after = WildlifeMigration.plan(common,rare,future,old,Set.of());
        assertEquals(Set.of(base),after.ordinary());
        assertEquals(before,after);
        assertTrue(after.rare().isEmpty());
        assertTrue(rare.getCriterion(id).isDone());
        assertEquals(HOME,after.places().positions().get(base));
        assertEquals(HOME,after.places().positions().get(id+".shiny"));
        assertEquals("",after.places().row(field,true).dimension());
        assertFalse(WildlifeMigration.matches(future,Set.of(base),Set.of()));
        assertTrue(WildlifeMigration.matches(future,Set.of(base,field),Set.of()));

        // Already imported books extend through vanilla's normal requirements update.
        var book = loaded("field_guide_v2",base,FIRST);
        var keys = new TreeSet<>(file("field_guide_v2").getAsJsonObject("criteria").keySet());
        keys.add(field);
        book.update(AdvancementRequirements.allOf(keys));
        assertTrue(book.getCriterion(base).isDone());
        assertFalse(book.getCriterion(field).isDone());
        assertTrue(book.grantProgress(field));
        assertEquals(field, WildlifeMigration.locationKey(field));
        var seen = after.places().first(field,FAR);
        var saved = Locations.CODEC.encodeStart(JsonOps.INSTANCE,seen).getOrThrow();
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow();
        assertEquals(new WildlifePages.Row(field,true,"minecraft:the_nether",-5,33),restored.row(field,true));
        assertSame(restored,restored.first(field,HOME));
        assertEquals(HOME,restored.positions().get(base));
        assertEquals(HOME,restored.positions().get(id+".shiny"));
        assertTrue(book.revokeProgress(field));
        assertEquals("",restored.row(field,false).dimension());
    }

    @Test void retiredSlotsCannotDonateAnAwardOrPinToFreshFieldEntries() throws Exception {
        for (String id : List.of("hedgehog", "superb_lyrebird", "desert_tortoise", "dwarf_chameleon", "red_panda", "ocean_sunfish", "gharial", "snowy_owl", "bearded_vulture", "greater_roadrunner", "springbok", "bluegill", "stoat", "burrowing_owl", "ptarmigan", "saiga", "crested_porcupine", "aardvark", "oilbird")) checkRetiredSlots(id);
    }

    private static void checkRetiredSlots(String id) throws Exception {
        String base = id+".base";
        for (String suffix : List.of("warm","pale")) {
            String key = id+"."+suffix;
            var past = loaded("field_guide",key,FIRST);
            var old = Locations.EMPTY.first(key,HOME);
            for (String extra : List.of(suffix,"field_a")) {
                var catalog = Map.of(id,List.of("base",extra));
                var imported = WildlifeMigration.plan(past,loaded("rare_sightings"),catalog,old,Set.of());
                assertEquals(Set.of(base),imported.ordinary());
                assertEquals(HOME,imported.places().positions().get(base));
                assertEquals(HOME,imported.places().positions().get(key));
                String target = id+"."+extra;
                assertEquals("",imported.places().row(target,true).dimension());
                var now = imported.places().first(WildlifeMigration.locationKey(target),FAR);
                assertEquals(FAR.dimension().toString(),now.row(target,true).dimension());
                assertEquals(HOME,now.positions().get(key));
                assertTrue(past.getCriterion(key).isDone());
                var shinyOnly = WildlifeMigration.plan(loaded("field_guide"),
                        loaded("rare_sightings",id,FIRST),catalog,Locations.EMPTY,Set.of());
                assertEquals(Set.of(base),shinyOnly.ordinary());
                assertTrue(shinyOnly.places().positions().isEmpty());
            }
        }
    }

    @Test void chameleonHistoryRequiresEarnedProgressAndAnUnambiguousSource() throws Exception {
        String id = "dwarf_chameleon", base = id+".base";
        var old = Locations.EMPTY.first(id+".shiny",HOME).first(id+".warm",FAR);
        var rare = loaded("rare_sightings",id,FIRST);
        var future = Map.of(id,List.of("base","field_a"));
        var common = loaded("field_guide",id+".warm",LATER);
        var plan = WildlifeMigration.plan(common,rare,future,old,Set.of());
        assertEquals(HOME,plan.places().positions().get(base));
        var known = old.first(base,FAR);
        assertSame(known,WildlifeMigration.plan(common,rare,future,known,Set.of()).places());
        assertTrue(common.revokeProgress(id+".warm"));
        var ambiguous = Map.of(id,List.of("base","field_a","other"));
        assertTrue(WildlifeMigration.plan(common,rare,ambiguous,old,Set.of()).ordinary().isEmpty());
        assertTrue(rare.revokeProgress(id));
        var revoked = WildlifeMigration.plan(common,rare,future,old,Set.of());
        assertTrue(revoked.ordinary().isEmpty());
        assertTrue(revoked.rare().isEmpty());
        assertSame(old,revoked.places());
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

    @Test void completedImportedGuideGainsOneUnearnedChameleonEntry() throws Exception {
        for (boolean hasNautilus : new boolean[]{false, true}) checkCompletedGuide(hasNautilus);
    }

    private void checkCompletedGuide(boolean hasNautilus) throws Exception {
        String entry = "dwarf_chameleon.field_a", base = "dwarf_chameleon.base";
        String nautilus = "minecraft_nautilus.real_a";
        var keys = new TreeSet<>(file("field_guide_v2").getAsJsonObject("criteria").keySet());
        assertTrue(keys.remove(entry));
        if (!hasNautilus) assertTrue(keys.remove(nautilus));
        var marker = loaded("imported_v2", "imported", FIRST);
        var book = loaded("field_guide_v2", base, FIRST);
        book.update(AdvancementRequirements.allOf(keys));
        keys.forEach(book::grantProgress);
        assertTrue(book.isDone());
        var encoded = AdvancementProgress.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow();
        var restored = AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        keys.add(entry);
        keys.add(nautilus);
        restored.update(AdvancementRequirements.allOf(keys));
        assertTrue(marker.isDone());
        assertFalse(restored.isDone());
        assertFalse(restored.getCriterion(entry).isDone());
        assertEquals(book.getCriterion(base).getObtained(), restored.getCriterion(base).getObtained());
        assertEquals(hasNautilus, restored.getCriterion(nautilus).isDone());
        assertTrue(restored.grantProgress(entry));
        if (!hasNautilus) {
            assertFalse(restored.isDone());
            assertTrue(restored.grantProgress(nautilus));
        }
        assertTrue(restored.isDone());
    }

    @Test void allFourStarfishColoursSurviveButTheRetiredRareCannotGiveSevenArms() throws Exception {
        String rare="starfish.shiny",purple="starfish.ochre_purple";
        var ordinary=loaded("field_guide","starfish.blue",FIRST,"starfish.red",FIRST,
                "starfish.ochre_orange",FIRST,purple,LATER);
        var oldRare=loaded("rare_sightings","starfish",FIRST);
        var places=Locations.EMPTY.first(purple,FAR).first(rare,HOME);
        var plan=WildlifeMigration.plan(ordinary,oldRare,WildlifeMorphs.forms(),places,WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of("starfish.blue","starfish.red","starfish.ochre_orange",purple),plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(places,plan.places());
        var rareOnly=WildlifeMigration.plan(loaded("field_guide"),oldRare,WildlifeMorphs.forms(),places,
                WildlifeMigration.WITHHELD_RARE);
        assertTrue(rareOnly.ordinary().isEmpty()&&rareOnly.rare().isEmpty());
        assertEquals("",places.row(rare,true).dimension());
        var live=loaded("rare_sightings_v2","narwhal",FIRST);
        assertTrue(live.getCriterion("narwhal").isDone());
        assertFalse(live.getCriterion("starfish").isDone());
        assertTrue(live.grantProgress("starfish"));
        String key=WildlifeMigration.locationKey(rare);
        assertEquals("v2:starfish.shiny",key);
        var next=places.first(key,FAR).first(key,HOME);
        var persisted=Locations.CODEC.encodeStart(JsonOps.INSTANCE,next).getOrThrow();
        var restored=Locations.CODEC.parse(JsonOps.INSTANCE,persisted).getOrThrow();
        assertEquals(HOME,restored.positions().get(rare));
        assertEquals(FAR,restored.positions().get(purple));
        assertEquals(new WildlifePages.Row(rare,true,FAR.dimension().toString(),FAR.x(),FAR.z()),restored.row(rare,true));
        assertEquals("",restored.row(rare,false).dimension());
    }

    @Test void earlierSeahorseColorsAndRetiredRareCannotGrantUnbanded() throws Exception {
        String extra="seahorse.field_a", yellow="seahorse.yellow";
        var places=Locations.EMPTY.first(yellow,HOME).first("seahorse.shiny",FAR);
        var plan=WildlifeMigration.plan(loaded("field_guide",yellow,FIRST,"seahorse.orange",LATER),
                loaded("rare_sightings","seahorse",FIRST),WildlifeMorphs.forms(),places,WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of(yellow,"seahorse.orange"),plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(places,plan.places());
        var book=loaded("field_guide_v2",yellow,FIRST,"seahorse.brown",LATER);
        assertFalse(book.getCriterion(extra).isDone());
        assertTrue(book.grantProgress(extra));
        assertFalse(book.grantProgress(extra));
        assertTrue(book.getCriterion(yellow).isDone() && book.getCriterion("seahorse.brown").isDone());
        assertFalse(book.getCriterion("seahorse.orange").isDone());
        assertEquals(FAR,places.first(extra,FAR).first(extra,HOME).positions().get(extra));
    }

    @Test void crabMottleNeedsOneNewSightingAndKeepsItsFirstLocation() throws Exception {
        checkFreshEntry("crab");
        checkRetiredSlots("crab");
        String base = "crab.base", mottle = "crab.field_a";
        assertFalse(file("rare_sightings_v2").getAsJsonObject("criteria").has("crab"));
        var progress = loaded("field_guide_v2", base, FIRST);
        var original = progress.getCriterion(base).getObtained();
        assertFalse(progress.getCriterion(mottle).isDone());
        assertTrue(progress.grantProgress(mottle));
        assertFalse(progress.grantProgress(mottle));
        var encoded = AdvancementProgress.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow();
        var saved = AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        saved.update(AdvancementRequirements.allOf(file("field_guide_v2").getAsJsonObject("criteria").keySet()));
        assertFalse(saved.grantProgress(mottle));
        assertEquals(original, saved.getCriterion(base).getObtained());
        assertTrue(saved.getCriterion(mottle).isDone());
        var pins = Locations.EMPTY.first(base, HOME).first(mottle, FAR);
        var restored = Locations.CODEC.parse(JsonOps.INSTANCE,
                Locations.CODEC.encodeStart(JsonOps.INSTANCE, pins).getOrThrow()).getOrThrow();
        assertSame(restored, restored.first(mottle, HOME));
        assertEquals(FAR.dimension().toString(), restored.row(mottle, true).dimension());
        assertEquals(HOME.dimension().toString(), restored.row(base, true).dimension());
    }

    @Test void retiredSecretarybirdColorsDoNotRevealTheWristMark() throws Exception {
        checkFreshEntry("secretarybird");
        checkRetiredSlots("secretarybird");
    }

    @Test void retiredGliderColorsDoNotRevealTheDorsalStripe() throws Exception {
        checkFreshEntry("sugar_glider");
        checkRetiredSlots("sugar_glider");
    }

    @Test void theRetiredWalrusAndGiraffeHaveSeparateOrdinaryAndNewRareHistory() throws Exception {
        var catalog = WildlifeMorphs.forms();
        var past = loaded("rare_sightings", "walrus", FIRST, "giraffe", LATER);
        var pins = Locations.EMPTY.first("walrus.shiny", HOME).first("giraffe.shiny", FAR)
                .first("giraffe.warm", FAR).first("v2:giraffe.warm", HOME);
        var onlyRare = WildlifeMigration.plan(loaded("field_guide"), past, catalog, pins,
                WildlifeMigration.WITHHELD_RARE);
        // The sole ordinary walrus kept species credit under the previous migration.
        // An old giraffe rare never identified which of its two ordinary coats was seen.
        assertEquals(Set.of("walrus.base"), onlyRare.ordinary());
        assertTrue(onlyRare.rare().isEmpty());
        assertEquals(HOME, onlyRare.places().positions().get("walrus.base"));
        var old = loaded("field_guide", "giraffe.warm", FIRST, "walrus.pale", LATER);
        var plan = WildlifeMigration.plan(old, past, catalog, pins, WildlifeMigration.WITHHELD_RARE);
        assertEquals(Set.of("giraffe.base", "walrus.base"), plan.ordinary());
        assertTrue(plan.rare().isEmpty());
        assertEquals(FAR, plan.places().positions().get("giraffe.base"));
        assertEquals(HOME, plan.places().positions().get(WildlifeMigration.locationKey("giraffe.warm")));

        var active = loaded("rare_sightings_v2", "starfish", FIRST, "narwhal", LATER);
        var common = loaded("field_guide_v2", "giraffe.warm", FIRST, "walrus.base", LATER);
        assertTrue(active.getCriterion("starfish").isDone() && active.getCriterion("narwhal").isDone());
        assertTrue(common.getCriterion("giraffe.warm").isDone() && common.getCriterion("walrus.base").isDone());
        var found = plan.places();
        for (String id : List.of("walrus", "giraffe")) {
            String key = id + ".shiny";
            String actual = WildlifeMigration.locationKey(key);
            assertEquals("v2:" + key, actual);
            assertTrue(past.getCriterion(id).isDone());
            assertFalse(active.getCriterion(id).isDone());
            assertEquals("", found.row(key, true).dimension());
            assertTrue(active.grantProgress(id));
            Place retired = id.equals("walrus") ? HOME : FAR;
            Place fresh = id.equals("walrus") ? FAR : HOME;
            found = found.first(actual, fresh).first(actual, retired);
            var saved = Locations.CODEC.encodeStart(JsonOps.INSTANCE, found).getOrThrow();
            found = Locations.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
            assertEquals(retired, found.positions().get(key));
            assertEquals(new WildlifePages.Row(key, true, fresh.dimension().toString(), fresh.x(), fresh.z()),
                    found.row(key, true));
            assertEquals("", found.row(key, false).dimension());
        }
    }
}
