package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import org.realisticworldgen.fabric.BrownBear;
import org.realisticworldgen.fabric.Crayfish;
import org.realisticworldgen.fabric.Narwhal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** One catalog for observation, advancement generation, book portraits and in-world skins.
 * A species can have built-in forms without taking part in either random roll. */
public final class WildlifeMorphs {
    private WildlifeMorphs() {}
    private static final String VANILLA = "minecraft_";
    private static final Map<String, List<String>> FORMS = new LinkedHashMap<>();
    private static final Map<String, Profile> PROFILES = new LinkedHashMap<>();
    private static final Map<EntityType<?>, Profile> TYPES = new IdentityHashMap<>();

    public record Palette(int shadow, int mid, int light, int strength, String design) {
        public Palette(int shadow, int mid, int light, int strength) {
            this(shadow, mid, light, strength, "");
        }
    }

    private record Profile(String species, boolean eligible, boolean generated, boolean minecraft, Set<String> hosts,
                           RarePattern shiny, boolean legacyRoll, boolean legacySlots, Map<String, Palette> drawings) {
        Palette palette(byte coat) {
            return switch (coat) {
                case 1 -> drawings.get(minecraft ? "real_a" : "warm");
                case 2 -> drawings.get(minecraft ? "real_b" : "pale");
                case ShinyCharm.FRESH_FIELD_A -> drawings.get("field_a");
                case ShinyCharm.SHINY -> shiny == null ? null : shiny.body();
                default -> null;
            };
        }

        // The original birth draw survives growth and reloads. Chicks, cubs, pups and
        // spotted calves reveal their ordinary field marks only as adults.
        byte visibleCoat(Entity animal) {
            // Territorial blue hides the olive bars in both the world and journal. Keep the stored draw.
            if (animal instanceof Pupfish fish && fish.skin() == PupfishRules.Skin.BLUE) return 0;
            byte coat = ShinyCharm.coat(animal, legacySlots);
            if (coat == ShinyCharm.FRESH_FIELD_A && animal instanceof org.realisticworldgen.fabric.Duck duck
                    && (duck.isBaby() || duck.drakePlumage())) return 0;
            if (coat == ShinyCharm.FRESH_FIELD_A && animal instanceof SnowshoeHare hare
                    && (hare.isBaby() || hare.coat() == org.realisticworldgen.planet.season.SeasonCoat.Coat.WINTER)) return 0;
            if (coat == ShinyCharm.FRESH_FIELD_A && animal instanceof Saiga saiga
                    && (saiga.isBaby() || saiga.coat() != SaigaCoat.SUMMER)) return 0;
            if (coat == ShinyCharm.FRESH_FIELD_A && animal instanceof Catfish fish
                    && !CatfishRules.normalScale(fish.scale())) return 0;
            if (coat == ShinyCharm.FRESH_FIELD_A && animal instanceof ReefShark shark && shark.isBaby()) return 0;
            if (coat == ShinyCharm.FRESH_FIELD_A && animal instanceof BrookTrout trout && trout.isBaby()) return 0;
            if (coat == ShinyCharm.FRESH_FIELD_A && animal instanceof Gemsbok calf && calf.isBaby()) return 0;
            if (coat == ShinyCharm.FRESH_FIELD_A && (animal instanceof BurrowingOwl owl && owl.isBaby()
                    || animal instanceof SnowMonkey infant && infant.isBaby()
                    || animal instanceof GlassFrog tadpole && tadpole.isBaby()
                    || animal instanceof Gorilla infant && infant.isBaby()
                    || animal instanceof Canary chick && chick.isBaby()
                    || animal instanceof MountainGoat kid && kid.isBaby()
                    || animal instanceof Marmot pup && pup.isBaby()
                    || animal instanceof Bison youngBison && youngBison.isBaby()
                    || animal instanceof org.realisticworldgen.fabric.Ibex ibex && ibex.isBaby()
                    || animal instanceof Elephant youngElephant && youngElephant.isBaby()
                    || animal instanceof WhiteRhinoceros rhino && rhino.isBaby()
                    || animal instanceof Kangaroo joey && joey.isBaby()
                    || animal instanceof Lion cub && cub.isBaby()
                    || animal instanceof RedDeer deer && deer.isBaby())) return 0;
            return coat;
        }

        boolean accepts(Entity animal) {
            // These markings are restricted to adults at both admission and observation.
            if (animal instanceof net.minecraft.world.entity.AgeableMob young && young.isBaby()
                    && (species.equals("grey_seal") || species.equals("southern_cassowary")
                    || species.equals("minecraft_turtle") || species.equals("minecraft_nautilus")
                    || species.equals("minecraft_parrot") || species.equals("minecraft_panda"))) return false;
            if (animal instanceof Narwhal calf && calf.isBaby()) return false;
            // A bee can reach adulthood inside a hive. No hidden adult decision at birth.
            if (animal instanceof net.minecraft.world.entity.animal.bee.Bee bee && bee.isBaby()) return false;
            if (hosts.isEmpty() || hosts.contains("*")) return !hosts.isEmpty();
            // Kob names a pattern shared by 256 dye pairs. Only predefined 5 matches this field mark.
            if (species.equals("minecraft_tropical_fish")) return Clownfish.host(animal);
            return hosts.contains(nativeForm(species, animal));
        }
    }

    // A new marking on a previously unmarked species uses a dedicated birth roll.
    // Migration must use the same list so an old journal gets credit for the base only.
    private static final Set<String> BASE_MARKINGS = Set.of(
        "aardvark", "alligator_snapping_turtle",
        "bearded_vulture", "bison", "bluegill", "burrowing_owl", "canary", "common_basilisk", "crab", "crested_porcupine", "desert_tortoise",
        "duck", "dwarf_chameleon", "elephant", "gemsbok", "gharial", "glass_frog", "gorilla", "greater_roadrunner",
        "hedgehog", "hippo", "ibex", "komodo_dragon", "lion", "marmot", "mole", "mountain_goat",
        "mudskipper", "narwhal", "oarfish", "ocean_sunfish", "oilbird", "peacock_mantis_shrimp", "platypus", "ptarmigan", "pupfish", "red_kangaroo", "red_panda",
        "reindeer", "saiga", "secretarybird", "shoebill", "snow_monkey", "snowshoe_hare", "snowy_owl", "spotted_garden_eel", "springbok",
        "stoat", "sugar_glider", "superb_lyrebird", "thorny_devil", "wandering_albatross", "white_rhinoceros");

    static boolean hasBaseMarking(String species) {
        return BASE_MARKINGS.contains(species);
    }

    static {
        var in = WildlifeMorphs.class.getResourceAsStream("/data/realistic_worldgen/wildlife_morphs.tsv");
        try (var reader = new BufferedReader(new InputStreamReader(Objects.requireNonNull(in), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.startsWith("#") || line.isBlank()) continue;
                var row = line.split("\t", -1);
                if (row.length != 6 || PROFILES.containsKey(row[0])) throw new IllegalStateException(line);
                var ordinary = List.of(row[1].split(","));
                boolean vanilla = row[0].startsWith(VANILLA);
                boolean singleBase = hasBaseMarking(row[0]);
                boolean wolfField = row[0].equals("maned_wolf");
                boolean sharedRare = row[0].equals("sable") || row[0].equals("brook_trout")
                        || row[0].equals("red_deer") || row[0].equals("reef_shark") || row[0].equals("catfish") || wolfField;
                boolean freshField = (singleBase || sharedRare) && ordinary.equals(List.of("base", "field_a"));
                if (singleBase && !freshField)
                    throw new IllegalStateException("Expected base and one independent marking for " + row[0]);
                // A tiger keeps two native hosts and its existing rare roll. Its new slot
                // must not classify those hosts as generated coats.
                boolean tigerField = row[0].equals("tiger") && ordinary.equals(List.of("taiga", "jungle", "field_a"));
                boolean yellowField = row[0].equals("seahorse")
                        && ordinary.equals(List.of("yellow", "brown", "orange", "field_a"));
                // Zebra keeps the legacy Shadow stripes slot and its bespoke Spotted skin.
                boolean zebraField = row[0].equals("plains_zebra")
                        && ordinary.equals(List.of("base", "warm", "field_a"))
                        && row[2].equals("shiny") && row[3].equals("ink")
                        && row[4].equals("ink") && row[5].equals("legacy");
                boolean independent = freshField || tigerField || yellowField;
                boolean hasRare = tigerField || freshField
                        && (sharedRare || row[0].equals("hippo") || row[0].equals("narwhal"));
                String rareRoll = wolfField ? "legacy" : hasRare ? "standard" : "-";
                if (ordinary.contains("field_a") && !zebraField && (!independent
                        || !row[2].equals(hasRare ? "shiny" : "-") || !row[3].equals("ink")
                        || !row[4].equals("-") || !row[5].equals(rareRoll))) {
                    throw new IllegalStateException("Invalid fresh field slot: " + row[0]);
                }
                boolean generated = zebraField || freshField || !vanilla && ordinary.getFirst().equals("base")
                        && ordinary.stream().allMatch(k -> k.equals("base") || k.equals("warm") || k.equals("pale"));
                boolean eligible = row[2].equals("shiny");
                String first = vanilla ? "real_a" : independent ? "field_a" : "warm";
                String second = vanilla ? "real_b" : zebraField ? "field_a" : "pale";
                if (vanilla && (row[5].equals("legacy")
                        || ordinary.contains(first) != !row[3].equals("-")
                        || ordinary.contains(second) != !row[4].equals("-"))) {
                    throw new IllegalStateException("Invalid independent Minecraft roll: " + row[0]);
                }
                if ((!eligible && !row[2].equals("-")) || ordinary.contains("shiny") || ordinary.contains("")
                        || ordinary.stream().distinct().count() != ordinary.size()) {
                    throw new IllegalStateException("Invalid ordinary forms: " + row[0]);
                }
                var all = new ArrayList<>(ordinary);
                if (eligible) all.add("shiny");
                FORMS.put(row[0], List.copyOf(all));
                // Legacy residents retain their original UUID roll even if their skin gets new markings.
                boolean legacy = row[5].equals("legacy");
                var pattern = RarePattern.get(row[0]);
                if (eligible ? !(legacy || row[5].equals("standard") && pattern != null) : !row[5].equals("-")) {
                    throw new IllegalStateException("Unknown rare roll or missing markings for " + row[0]);
                }
                Pigment warm = pigment(row[3]), pale = pigment(row[4]);
                var drawings = new LinkedHashMap<String, Palette>();
                for (String form : ordinary) {
                    Pigment pigment = form.equals(first) ? warm : form.equals(second) ? pale : null;
                    String design = row[0] + "." + form;
                    if (pigment != null) {
                        Palette p = pigment.palette;
                        drawings.put(form, new Palette(p.shadow, p.mid, p.light, p.strength, design));
                    }
                }
                // Retiring the rare artwork must not reshuffle unsaved UUID slots. These
                // four low-word species still show ordinary markings. Slot 3 falls back to base.
                boolean legacySlots = legacy || !eligible && switch (row[0]) {
                    case "american_pika", "capybara", "sea_otter", "wolverine" -> true;
                    default -> false;
                };
                String host = FieldMarks.register(row[0], all, generated);
                if (row[0].equals("giraffe") && (!"*".equals(host) || !eligible || legacy
                        || !ordinary.equals(List.of("base", "warm")) || !"ink".equals(row[3])))
                    throw new IllegalStateException("Unspotted giraffes share the native skins with netted lower legs");
                if (row[0].equals("walrus") && (!"base".equals(host) || !eligible || legacy
                        || !ordinary.equals(List.of("base"))))
                    throw new IllegalStateException("Paired extra tusks require the native walrus");
                if (row[0].equals("starfish") && (!"ochre_purple".equals(host) || !eligible || legacy
                        || !ordinary.equals(List.of("red", "blue", "ochre_orange", "ochre_purple"))))
                    throw new IllegalStateException("Seven arms require a purple ochre star and the four native colours");
                if (row[0].equals("minecraft_tropical_fish") && (eligible || ordinary.contains("real_b")
                        || ordinary.contains("real_a") && (!"kob".equals(host) || !"ink".equals(row[3])
                        || !ordinary.equals(List.of("kob", "sunstreak", "snooper", "dasher", "brinely", "spotty",
                        "flopper", "stripey", "glitter", "blockfish", "betty", "clayfish", "real_a")))))
                    throw new IllegalStateException("Broad middle bar requires stable native patterns and a Kob host");
                if (row[0].equals("minecraft_horse") && ordinary.contains("real_b")
                        && (!"brown".equals(host) || eligible || !ordinary.equals(List.of(
                        "white", "creamy", "chestnut", "brown", "black", "gray", "dark_brown", "real_a", "real_b"))))
                    throw new IllegalStateException("Horse field markings require the original brown host and stable slots");
                if (row[0].equals("minecraft_trader_llama") && (eligible || ordinary.contains("real_b")
                        && (!"brown".equals(host) || !ordinary.equals(List.of(
                        "creamy", "white", "brown", "gray", "real_a", "real_b")))))
                    throw new IllegalStateException("Trader spots require stable slots on brown without a rare roll");
                if (singleBase && !"base".equals(host))
                    throw new IllegalStateException("Expected a base-only marking for " + row[0]);
                if (sharedRare && freshField && !"*".equals(host))
                    throw new IllegalStateException("Expected both base and rare markings for " + row[0]);
                if (yellowField && !"yellow".equals(host))
                    throw new IllegalStateException("Unbanded requires a yellow seahorse");
                PROFILES.put(row[0], new Profile(row[0], eligible, generated, vanilla,
                        host == null ? Set.of() : Set.of(host.split(",")),
                        pattern, legacy, legacySlots, Map.copyOf(drawings)));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        RarePattern.verify(FORMS);
        FieldMarks.verify(FORMS);
    }

    /** A dash leaves the artist's native variant, bespoke rare skin or existing tint in charge. */
    private static Pigment pigment(String key) {
        return key.equals("-") ? null : Pigment.valueOf(key.toUpperCase(Locale.ROOT));
    }

    static void indexTypes() {
        for (var profile : PROFILES.values()) {
            var id = speciesId(profile.species);
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id)
                    .orElseThrow(() -> new IllegalStateException("Unknown wildlife type " + id));
            TYPES.put(type, profile);
        }
    }

    public static Identifier speciesId(String key) {
        return key.startsWith(VANILLA) ? Identifier.withDefaultNamespace(key.substring(VANILLA.length()))
                : Identifier.fromNamespaceAndPath("realistic_worldgen", key);
    }

    public static Map<String, List<String>> forms() {
        return Collections.unmodifiableMap(FORMS);
    }

    private static Profile profile(Entity entity) {
        // The command-only killer bunny shares the passive rabbit's type.
        if (entity instanceof Rabbit rabbit && rabbit.getVariant() == Rabbit.Variant.EVIL) return null;
        if (entity instanceof SkeletonHorse horse && !ShinyCharm.rescued(horse)) return null;
        return TYPES.get(entity.getType());
    }

    public static String species(Entity entity) {
        var profile = profile(entity);
        return profile == null ? null : profile.species;
    }

    static boolean eligible(Entity entity) {
        var profile = profile(entity);
        return profile != null && profile.eligible && profile.accepts(entity);
    }

    static boolean hasRoll(Entity entity) {
        var profile = profile(entity);
        return profile != null && !profile.hosts.isEmpty();
    }

    static boolean minecraft(Entity entity) {
        var p = TYPES.get(entity.getType());
        return p != null && p.minecraft;
    }

    static boolean canRoll(Entity entity) {
        var p = profile(entity);
        return p != null && p.accepts(entity);
    }

    static boolean legacyRoll(String species) {
        var profile = PROFILES.get(species);
        return profile != null && profile.legacyRoll();
    }

    static boolean legacyRoll(Entity entity) {
        var profile = profile(entity);
        return profile != null && profile.legacyRoll();
    }

    static boolean legacySlots(Entity entity) {
        var p = profile(entity);
        return p != null && p.legacySlots;
    }

    public static Palette palette(Entity entity) {
        return skinPalette(entity);
    }

    /** Only a current, individually authored design may ask the client for a skin. */
    public static Palette skinPalette(String species, String form) {
        var p = PROFILES.get(species);
        if (p == null) return null;
        return form.equals("shiny") ? p.palette(ShinyCharm.SHINY) : p.drawings.get(form);
    }

    public static Palette skinPalette(Entity entity) {
        var p = profile(entity);
        if (p == null || (p.drawings.isEmpty() && p.shiny == null)) return null;
        if (entity instanceof Ptarmigan bird && !bird.summerAdult()) return null;
        byte coat = p.visibleCoat(entity);
        return coat == 0 || !p.accepts(entity) ? null : p.palette(coat);
    }

    // Stored bytes describe a specific slot, never a position in today's list.
    // A native "warm" cow and a native "pale" wolf must never become custom designs.
    static String rolledForm(String species, byte coat) {
        var forms = FORMS.get(species);
        if (forms == null) return "base";
        boolean vanilla = species.startsWith(VANILLA);
        String key = switch (coat) {
            case 1 -> vanilla ? "real_a" : "warm";
            case 2 -> vanilla ? "real_b" : "pale";
            case ShinyCharm.FRESH_FIELD_A -> "field_a";
            case ShinyCharm.SHINY -> "shiny";
            default -> "base";
        };
        return forms.contains(key) ? key : "base";
    }

    public static Palette palette(String species, String form) {
        return skinPalette(species, form);
    }

    public static String label(String species, String form) {
        var entry = FieldMarks.get(species, form);
        if (entry != null) return entry.label();
        if (!form.equals("base")) return null;
        return switch (species) {
            case "lizard" -> "green";
            case "lava_lizard", "stoat" -> FieldMarks.describe(species, form).label();
            case "manta_ray" -> "chevron A";
            case "freshwater_mussel" -> "pearl";
            default -> PROFILES.containsKey(species) ? "standard" : null;
        };
    }

    public static String form(String species, Entity mob) {
        var profile = PROFILES.get(species);
        if (profile == null) return "base";
        if (mob instanceof SkeletonHorse horse && !ShinyCharm.rescued(horse)) return "unlisted";
        // Visibility follows the local coat. Never close the birth draw for a winter chick.
        if (mob instanceof Ptarmigan bird && !bird.summerAdult()) return "base";
        var forms = FORMS.get(species);
        if (forms.size() == 1 && forms.getFirst().equals("base")) return "base";
        if (profile.accepts(mob)) {
            String extra = rolledForm(species, profile.visibleCoat(mob));
            if (!extra.equals("base")) return extra;
        }
        // Both ordinary chevron pups use the same sheet. Their A/B belly marks
        // are only visible after growth. Black and pink pups have distinct artwork.
        if (mob instanceof MantaRay ray && ray.pup() && ray.skin() != MantaRay.Skin.BLACK) return "unlisted";
        return nativeForm(species, mob);
    }

    private static String nativeForm(String species, Entity mob) {
        var forms = FORMS.get(species);
        var p = PROFILES.get(species);
        if (p.generated || (p.minecraft && forms.getFirst().equals("base"))) return "base";
        // Vanilla's special names hide both the field coat and the underlying
        // variant. Match MobRenderer.checkMagicName even on a pre-field save.
        if (mob instanceof Rabbit || mob instanceof Sheep) {
            var name = mob.getCustomName();
            String mask = mob instanceof Rabbit ? "Toast" : "jeb_";
            if (name != null && mask.equals(name.getString(mask.length() + 1))) return "unlisted";
        }
        // Preserve underlying vanilla data. Horse markings, tropical dyes and sound
        // variants stay visible/audible without multiplying the required combinations.
        String selected = switch (mob) {
            case BrownBear bear -> "coat_" + bear.coatVariant();
            case CaveWoodrat rat -> key(rat.variant());
            case Crayfish fish -> key(fish.variant());
            case DartFrog frog -> key(frog.form());
            case Flamingo bird -> key(bird.variant());
            case FreshwaterMussel mussel -> mussel.kind() == FreshwaterMusselContent.Kind.SWAN ? "swan" : "base";
            case LavaLizard lava -> lava.look() == LavaLizard.Look.BASALT ? "base" : key(lava.look());
            case Lizard lizard -> lizard.form() == Lizard.Variant.SANDY ? "sandy" : "base";
            case MacawFlock flock -> (flock.seed() & 1) == 0 ? "scarlet" : "blue";
            case MantaRay ray -> ray.skin() == MantaRay.Skin.CHEVRON_A ? "base" : key(ray.skin());
            case Seahorse fish -> key(fish.variant());
            case SeaSlug slug -> "skin_" + slug.variant();
            case Snail snail -> "shell_" + snail.variant();
            case SquatLobster ignored -> "ivory";
            case Starfish star -> key(star.variant());
            case Tiger tiger -> tiger.taiga() ? "taiga" : "jungle";
            case Panda panda -> key(panda.getVariant());
            case Sheep sheep -> key(sheep.getColor());
            default -> vanilla(species, mob);
        };
        return forms.contains(selected) ? selected : "unlisted";
    }

    private static String vanilla(String species, Entity mob) {
        Object value = switch (species) {
            case "minecraft_axolotl" -> mob.get(DataComponents.AXOLOTL_VARIANT);
            case "minecraft_cat" -> mob.get(DataComponents.CAT_VARIANT);
            case "minecraft_chicken" -> mob.get(DataComponents.CHICKEN_VARIANT);
            case "minecraft_cow" -> mob.get(DataComponents.COW_VARIANT);
            case "minecraft_fox" -> mob.get(DataComponents.FOX_VARIANT);
            case "minecraft_frog" -> mob.get(DataComponents.FROG_VARIANT);
            case "minecraft_horse" -> mob.get(DataComponents.HORSE_VARIANT);
            case "minecraft_llama", "minecraft_trader_llama" -> mob.get(DataComponents.LLAMA_VARIANT);
            case "minecraft_mooshroom" -> mob.get(DataComponents.MOOSHROOM_VARIANT);
            case "minecraft_parrot" -> mob.get(DataComponents.PARROT_VARIANT);
            case "minecraft_pig" -> mob.get(DataComponents.PIG_VARIANT);
            case "minecraft_rabbit" -> mob.get(DataComponents.RABBIT_VARIANT);
            case "minecraft_salmon" -> mob.get(DataComponents.SALMON_SIZE);
            case "minecraft_tropical_fish" -> mob.get(DataComponents.TROPICAL_FISH_PATTERN);
            case "minecraft_wolf" -> mob.get(DataComponents.WOLF_VARIANT);
            default -> null;
        };
        if (value instanceof Enum<?> variant) return key(variant);
        if (value instanceof Holder<?> holder) {
            var key = holder.unwrapKey().orElse(null);
            if (key != null && key.identifier().getNamespace().equals("minecraft")) return key.identifier().getPath();
        }
        // A foreign data pack variant must not award a lookalike native criterion.
        return "unlisted";
    }

    private static String key(Enum<?> variant) {
        return variant.name().toLowerCase(Locale.ROOT);
    }
}
