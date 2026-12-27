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

/** One catalog for observation, advancement generation, book portraits and in-world skins.
 * Old criteria remain valid. Only new vanilla species need a namespace in their book key. */
public final class WildlifeMorphs {
    private WildlifeMorphs() {}
    private static final String VANILLA = "minecraft_";
    private static final Map<String, List<String>> FORMS = new LinkedHashMap<>();
    private static final Map<String, Profile> PROFILES = new LinkedHashMap<>();
    private static final Map<EntityType<?>, Profile> TYPES = new IdentityHashMap<>();

    public record Palette(int shadow, int mid, int light, int strength) {}

    private record Profile(String species, boolean eligible, boolean generated, Pigment warm, Pigment pale,
                           Pigment shiny) {
        // All 30 pre-existing rare skins are authored and use the original UUID roll.
        boolean legacyRoll() { return eligible && shiny == null; }

        Pigment pigment(byte coat) {
            return switch (coat) {
                case 1 -> warm;
                case 2 -> pale;
                case ShinyCharm.SHINY -> shiny;
                default -> null;
            };
        }
    }

    static {
        var in = WildlifeMorphs.class.getResourceAsStream("/data/realistic_worldgen/wildlife_morphs.tsv");
        try (var reader = new BufferedReader(new InputStreamReader(Objects.requireNonNull(in), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.startsWith("#") || line.isBlank()) continue;
                var row = line.split("\t", -1);
                if (row.length != 6 || PROFILES.containsKey(row[0])) throw new IllegalStateException(line);
                var ordinary = List.of(row[1].split(","));
                boolean generated = ordinary.equals(List.of("base", "warm", "pale"));
                boolean eligible = row[2].equals("shiny");
                var all = new ArrayList<>(ordinary);
                if (eligible) all.add("shiny");
                FORMS.put(row[0], List.copyOf(all));
                PROFILES.put(row[0], new Profile(row[0], eligible, generated, pigment(row[3]), pigment(row[4]), pigment(row[5])));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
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
        return profile != null && profile.eligible;
    }

    static boolean legacyRoll(Entity entity) {
        var profile = profile(entity);
        return profile != null && profile.legacyRoll();
    }

    public static Palette palette(Entity entity) {
        var profile = profile(entity);
        if (profile == null || !profile.eligible) return null;
        var pigment = profile.pigment(ShinyCharm.coat(entity, profile.legacyRoll()));
        return pigment == null ? null : pigment.palette;
    }

    private static Pigment pigment(String species, String form) {
        var profile = PROFILES.get(species);
        if (profile == null) return null;
        return switch (form) {
            case "warm" -> profile.warm;
            case "pale" -> profile.pale;
            case "shiny" -> profile.shiny;
            default -> null;
        };
    }

    public static Palette palette(String species, String form) {
        var pigment = pigment(species, form);
        return pigment == null ? null : pigment.palette;
    }

    public static String label(String species, String form) {
        var pigment = pigment(species, form);
        if (pigment != null) return pigment.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        if (!form.equals("base")) return null;
        return switch (species) {
            case "lizard" -> "green";
            case "lava_lizard" -> "basalt";
            case "manta_ray" -> "chevron A";
            case "freshwater_mussel" -> "pearl";
            default -> PROFILES.containsKey(species) && PROFILES.get(species).generated ? "standard" : null;
        };
    }

    public static String form(String species, Entity mob) {
        var profile = PROFILES.get(species);
        if (profile == null || !profile.eligible) return "base";
        if (mob instanceof SkeletonHorse horse && !ShinyCharm.rescued(horse)) return "unlisted";
        byte coat = ShinyCharm.coat(mob, profile.legacyRoll());
        if (coat == ShinyCharm.SHINY) return "shiny";
        if (profile.generated) return FORMS.get(species).get(coat);
        // Preserve underlying vanilla data. Horse markings, tropical dyes and sound
        // variants stay visible/audible without multiplying the required combinations.
        return switch (mob) {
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
            case SquatLobster lobster -> key(lobster.variant());
            case Starfish star -> key(star.variant());
            case Tiger tiger -> tiger.taiga() ? "taiga" : "jungle";
            case Panda panda -> key(panda.getVariant());
            case Sheep sheep -> key(sheep.getColor());
            default -> vanilla(species, mob);
        };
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
