package org.realisticworldgen.fabric.fauna;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.resources.Identifier;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.realisticworldgen.fabric.fauna.WildlifeSightings.Locations;
import org.realisticworldgen.fabric.fauna.WildlifeSightings.Place;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Import the two hidden r121 journals once. Vanilla prunes removed criteria before JOIN,
 * so their original advancement IDs and criterion names must remain in the data pack. */
final class WildlifeMigration {
    private WildlifeMigration() {}

    private static final Identifier OLD_COMMON = id("field_guide");
    private static final Identifier OLD_RARE = id("rare_sightings");
    private static final Identifier IMPORT = id("imported_v2");

    // Species whose *new* rare has the same key but no continuity with the previous one.
    // Removed keys are always excluded, even when this set is empty.
    static final Set<String> WITHHELD_RARE = Set.of(
            "adelie_penguin", "anaconda", "andean_condor", "astral_bell", "atlantic_puffin", "badger",
            "basalt_sentinel", "brook_trout", "brown_bear", "catfish", "chorus_oracle", "crayfish",
            "dart_frog", "emperor_penguin", "furnace_maw", "garter_snake", "geode_mimic", "giant_anteater", "giraffe",
            "heron", "hippo", "lynx", "manta_ray", "minecraft_bat", "minecraft_camel", "minecraft_cat", "minecraft_cow",
            "minecraft_dolphin", "minecraft_fox", "minecraft_ocelot", "moose", "narwhal", "orca", "pike", "pyre_wisp",
            "raccoon", "red_deer", "reef_shark", "rift_bound", "ring_tailed_lemur", "river_otter", "robin",
            "sable", "sidewinder", "soul_lantern", "squirrel", "star_weaver", "starfish", "tiger", "veilwing", "walrus", "whale",
            "woodpecker");

    // These r121 synthetic keys do not identify later field marks.
    // Retired color keys stay reserved even if their names return.
    // Never match just the suffix: pale wolves and warm cows are native variants.
    static final Set<String> WITHHELD_ORDINARY = Set.of(
            "aardvark.pale", "aardvark.warm",
            "african_wild_dog.pale", "african_wild_dog.warm",
            "alligator_snapping_turtle.pale", "alligator_snapping_turtle.warm",
            "american_pika.warm", "anaconda.warm",
            "australian_lungfish.warm", "badger.warm", "barn_owl.pale", "barn_owl.warm",
            "bearded_vulture.pale", "bearded_vulture.warm", "beaver.pale",
            "bighorn_sheep.warm", "bison.pale", "bison.warm",
            "blind_cave_fish.warm", "bluegill.pale", "bluegill.warm",
            "burrowing_owl.pale", "burrowing_owl.warm",
            "canary.pale", "canary.warm",
            "canyon_wren.warm", "capybara.pale", "capybara.warm",
            "chimpanzee.pale", "chimpanzee.warm", "common_basilisk.pale", "common_basilisk.warm",
            "crab.pale", "crab.warm",
            "crested_porcupine.pale", "crested_porcupine.warm",
            "crocodile.warm", "dipper.warm", "duck.pale", "duck.warm", "dung_beetle.warm",
            "desert_tortoise.pale", "desert_tortoise.warm",
            "dwarf_chameleon.pale", "dwarf_chameleon.warm", "elephant.pale", "elephant.warm",
            "fennec.pale", "fennec.warm", "fishing_cat.warm", "garter_snake.pale", "garter_snake.warm",
            "gemsbok.pale", "gemsbok.warm", "gharial.pale", "gharial.warm",
            "glass_frog.pale", "glass_frog.warm",
            "gorilla.pale", "gorilla.warm",
            "greater_roadrunner.pale", "greater_roadrunner.warm",
            "gerenuk.warm", "giant_anteater.pale", "giant_anteater.warm", "giraffe.warm", "grey_seal.warm",
            "hedgehog.pale", "hedgehog.warm", "hippo.pale", "hippo.warm",
            "heron.warm", "ibex.pale", "ibex.warm", "jaguar.warm", "kakapo.warm", "kingfisher.warm",
            "komodo_dragon.pale", "komodo_dragon.warm", "lynx.warm", "malayan_colugo.warm",
            "lion.pale", "lion.warm",
            "maned_wolf.pale", "maned_wolf.warm",
            "marmot.pale", "marmot.warm",
            "mole.pale", "mole.warm",
            "mountain_goat.pale", "mountain_goat.warm",
            "meerkat.warm", "mudskipper.pale", "mudskipper.warm", "musk_ox.warm", "newt.pale", "newt.warm", "okapi.warm", "opossum.pale",
            "narwhal.pale", "narwhal.warm",
            "oarfish.pale", "oarfish.warm",
            "ocean_sunfish.pale", "ocean_sunfish.warm",
            "oilbird.pale", "oilbird.warm",
            "opossum.warm", "orca.pale", "orca.warm", "ostrich.warm", "painted_turtle.pale",
            "painted_turtle.warm", "pike.warm", "plains_zebra.warm", "rhinoceros_hornbill.warm",
            "peacock_mantis_shrimp.pale", "peacock_mantis_shrimp.warm",
            "platypus.pale", "platypus.warm",
            "ptarmigan.pale", "ptarmigan.warm", "pupfish.pale", "pupfish.warm",
            "red_kangaroo.pale", "red_kangaroo.warm",
            "red_panda.pale", "red_panda.warm",
            "reindeer.pale", "reindeer.warm",
            "river_otter.warm", "robin.pale", "robin.warm", "rock_dove.warm",
            "saiga.pale", "saiga.warm",
            "secretarybird.pale", "secretarybird.warm",
            "shoebill.pale", "shoebill.warm", "sidewinder.pale",
            "sidewinder.warm", "snow_bunting.warm", "snow_leopard.warm", "southern_cassowary.warm",
            "snow_monkey.pale", "snow_monkey.warm",
            "snowshoe_hare.pale", "snowshoe_hare.warm",
            "snowy_owl.pale", "snowy_owl.warm",
            "spectacled_flying_fox.warm", "spider_monkey.pale", "spider_monkey.warm", "spotted_hyena.warm",
            "springbok.pale", "springbok.warm",
            "squirrel.warm", "stoat.pale", "stoat.warm", "sugar_glider.pale", "sugar_glider.warm",
            "superb_lyrebird.pale", "superb_lyrebird.warm", "texas_horned_lizard.pale", "texas_horned_lizard.warm",
            "thorny_devil.pale", "thorny_devil.warm",
            "upside_down_jellyfish.warm", "vicuna.warm", "wandering_albatross.pale", "wandering_albatross.warm",
            "whale.warm", "whale_shark.warm",
            "white_rhinoceros.pale", "white_rhinoceros.warm", "wild_boar.pale",
            "wild_boar.warm", "wildebeest.warm", "wolverine.pale", "wolverine.warm", "woodpecker.pale",
            "woodpecker.warm", "yellow_perch.warm");

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("realistic_worldgen", "wildlife/" + name);
    }

    // A newly discovered, redefined form must get its own first pin. Preserve the old
    // location in the original map for history. The internal prefix never goes on the wire.
    static String locationKey(String key) {
        return locationKey(key, WITHHELD_RARE);
    }

    static String locationKey(String key, Set<String> withheld) {
        if (WITHHELD_ORDINARY.contains(key)) return "v2:" + key;
        return !withheld.isEmpty() && key.endsWith(".shiny") && withheld.contains(key.substring(0, key.length()-6))
                ? "v2:" + key : key;
    }

    static Locations transfer(ServerPlayer player, Identifier commonId, Identifier rareId, Locations places) {
        var registry = player.level().getServer().getAdvancements();
        var book = player.getAdvancements();
        var marker = registry.get(IMPORT);
        if (marker == null || !marker.value().criteria().keySet().equals(Set.of("imported"))
                || book.getOrStartProgress(marker).isDone()) return places;
        var oldCommon = registry.get(OLD_COMMON);
        var oldRare = registry.get(OLD_RARE);
        var common = registry.get(commonId);
        var rare = registry.get(rareId);
        // Retry on the next successful reload if a pack has omitted or replaced the journals.
        if (oldCommon == null || oldRare == null || common == null || rare == null
                || oldCommon.value().criteria().size() != 824 || oldRare.value().criteria().size() != 256) return places;
        var ordinaryHistory = book.getOrStartProgress(oldCommon);
        var rareHistory = book.getOrStartProgress(oldRare);
        if (!ordinaryHistory.hasProgress() && !rareHistory.hasProgress()) return places;

        var catalog = WildlifeMorphs.forms();
        if (!matches(catalog, common.value().criteria().keySet(), rare.value().criteria().keySet())) return places;
        var plan = plan(ordinaryHistory, rareHistory, catalog, places, WITHHELD_RARE);
        // Use vanilla awards for listener and advancement tree updates. The completion
        // marker shares the progress file with the transferred criteria. Later revocations
        // stay revoked. The original first-sighting milestone is never modified.
        if (copy(book, common, plan.ordinary()) && copy(book, rare, plan.rare())) book.award(marker, "imported");
        return plan.places();
    }

    private static boolean copy(PlayerAdvancements book, AdvancementHolder entry, Set<String> keys) {
        var active = book.getOrStartProgress(entry);
        for (var key : keys) {
            if (!active.getCriterion(key).isDone() && !book.award(entry,key)) return false;
        }
        return true;
    }

    static boolean matches(Map<String,List<String>> catalog, Set<String> ordinary, Set<String> rare) {
        int forms = 0, rares = 0;
        for (var row : catalog.entrySet()) {
            for (String form : row.getValue()) {
                if (form.equals("shiny")) {
                    if (!rare.contains(row.getKey())) return false;
                    rares++;
                } else {
                    if (!ordinary.contains(row.getKey()+"."+form)) return false;
                    forms++;
                }
            }
        }
        return ordinary.size() == forms && rare.size() == rares;
    }

    record Plan(Set<String> ordinary, Set<String> rare, Locations places) {}

    /** Iterate the active register in order. Only an earned, known old criterion contributes.
     * A location, including a pin left behind by a revocation, never grants progress. */
    static Plan plan(AdvancementProgress common, AdvancementProgress rare, Map<String,List<String>> catalog,
                     Locations places, Set<String> withheld) {
        var ordinaryKeys = new LinkedHashSet<String>();
        var rareKeys = new LinkedHashSet<String>();
        var pins = new HashMap<>(places.positions());
        for (var row : catalog.entrySet()) {
            String species = row.getKey(), base = species+".base";
            var forms = row.getValue();
            for (String form : forms) {
                if (form.equals("shiny")) continue;
                String key = species+"."+form;
                if (!WITHHELD_ORDINARY.contains(key) && earned(common,key)) ordinaryKeys.add(key);
            }
            boolean oldRare = earned(rare,species);
            boolean continues = forms.contains("shiny") && !withheld.contains(species);
            if (oldRare && continues) rareKeys.add(species);

            // Pearl and banded were fictional skins of the same ivory squat lobster.
            // Preserve either encounter, including any older pin, as a species sighting.
            if (species.equals("squat_lobster") && forms.contains("ivory")) {
                Source first = null;
                for (String key : List.of("squat_lobster.pearl", "squat_lobster.banded")) {
                    if (!earned(common, key)) continue;
                    ordinaryKeys.add("squat_lobster.ivory");
                    first = earlier(first, common, key, places.positions().get(key));
                }
                if (oldRare && !continues) {
                    ordinaryKeys.add("squat_lobster.ivory");
                    first = earlier(first, rare, species, places.positions().get(species+".shiny"));
                }
                if (first != null && pins.size() < WildlifePages.LIMIT)
                    pins.putIfAbsent("squat_lobster.ivory", first.place());
            }
            // Only the old generic three-slot family had all three names. A named pale
            // wolf, warm chicken, etc. must never fall back to a different native coat.
            String warm = species+".warm", pale = species+".pale";
            if (!forms.contains("base") || common.getCriterion(base)==null
                    || common.getCriterion(warm)==null || common.getCriterion(pale)==null) continue;
            Source earliest = null;
            if ((!forms.contains("warm") || WITHHELD_ORDINARY.contains(warm)) && earned(common,warm)) {
                ordinaryKeys.add(base);
                earliest = earlier(earliest, common, warm, places.positions().get(warm));
            }
            if ((!forms.contains("pale") || WITHHELD_ORDINARY.contains(pale)) && earned(common,pale)) {
                ordinaryKeys.add(base);
                earliest = earlier(earliest, common, pale, places.positions().get(pale));
            }
            // Extra independently rolled markings cannot tell us the animal's old native
            // variant. Only collapse a retired shiny where its original base is unambiguous.
            if (oldRare && !continues && (forms.size()==1 || singleFieldBase(species, forms)
                    || (species.startsWith("minecraft_")
                    && forms.stream().allMatch(f -> switch (f) {
                        case "base", "real_a", "real_b", "shiny" -> true;
                        default -> false;
                    })))) {
                ordinaryKeys.add(base);
                earliest = earlier(earliest, rare, species, places.positions().get(species+".shiny"));
            }
            if (earliest != null && pins.size() < WildlifePages.LIMIT) pins.putIfAbsent(base, earliest.place());
        }
        var next = pins.size()==places.positions().size() ? places : new Locations(pins);
        return new Plan(ordinaryKeys, rareKeys, next);
    }

    // The previous journal recognized only one base for these species. New independent
    // marks cannot invalidate that credit or tell us which mark was seen.
    private static boolean singleFieldBase(String species, List<String> forms) {
        // A retired walrus skin qualified for the sole ordinary entry before the new tusks.
        if (species.equals("walrus")) return forms.equals(List.of("base", "shiny"));
        return WildlifeMorphs.hasBaseMarking(species)
                && forms.stream().allMatch(form -> switch (form) {
            case "base", "field_a", "warm", "pale" -> true;
            // A retired color establishes the species, never new freckles or a pair of tusks.
            case "shiny" -> species.equals("hippo") || species.equals("narwhal");
            default -> false;
        });
    }

    private static boolean earned(AdvancementProgress history, String key) {
        var progress = history.getCriterion(key);
        return progress != null && progress.isDone();
    }

    private record Source(Instant when, Place place) {}

    private static Source earlier(Source previous, AdvancementProgress history, String criterion, Place place) {
        if (place == null) return previous;
        var at = history.getCriterion(criterion).getObtained();
        return previous == null || at.isBefore(previous.when()) ? new Source(at, place) : previous;
    }
}
