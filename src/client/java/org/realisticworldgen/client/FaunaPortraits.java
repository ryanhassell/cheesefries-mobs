package org.realisticworldgen.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs.Palette;

import java.util.HashMap;
import java.util.Map;

/** Color plates use the existing illustrated item art. Keep the portrait cache per
 * open book. A silhouette requires no texture lookup and cannot disclose a morph. */
final class FaunaPortraits {
    private final Map<String, Map<String, Identifier>> plates = new HashMap<>();

    void draw(GuiGraphicsExtractor g, Entry entry, int x, int y, int scale) {
        String species = entry.species();
        if (!entry.seen()) {
            FaunaSilhouettes.draw(g, species, x, y, scale, 0xff746554);
            return;
        }
        var plate = plates.computeIfAbsent(species, key -> new HashMap<>())
                .computeIfAbsent(entry.form(), form -> MorphTextures.apply(source(species), ink(species, form)));
        int size = 16 * scale;
        g.blit(GuiPipeline.TEXTURED, plate, x, y, 0, 0, size, size, 16, 16, 16, 16);
    }

    static Identifier source(String species) {
        var id = WildlifeMorphs.speciesId(species);
        // A few small creatures have no egg or use a generic vanilla egg. Use a
        // matching animal illustration instead of a block or an unrelated feather.
        String item = switch (species) {
            case "earthworm" -> "earthworm";
            case "pike", "sturgeon" -> "raw_" + species;
            case "bat_colony" -> "bat_spawn_egg";
            case "oilbird" -> "cave_swiftlet_spawn_egg";
            case "pocket_gopher" -> "grass_mouse_spawn_egg";
            case "harvester_ant", "termite" -> "leafcutter_ant_spawn_egg";
            case "lava_lizard" -> "lizard_spawn_egg";
            case "embered" -> "blaze_powder";
            case "smoldered" -> "charcoal";
            default -> id.getPath() + "_spawn_egg";
        };
        String asset = "textures/item/" + item + ".png";
        return switch (species) {
            case "bat_colony", "embered", "smoldered" -> Identifier.withDefaultNamespace(asset);
            default -> id.withPath(asset);
        };
    }

    // New coats share the exact in-world ramp. For native and previously hand-painted
    // skins the stamp suggests the animal's color. Markings, sizes and facial traits
    // are identified by the printed form name, never inferred from a tinted body.
    static Palette ink(String species, String form) {
        var actual = WildlifeMorphs.palette(species, form);
        if (actual != null) return actual;
        int color = switch (species + "." + form) {
            case "squirrel.warm", "brown_bear.coat_2" -> 0x543128;
            case "squirrel.pale", "brown_bear.coat_1", "lizard.sandy" -> 0xd9b674;
            case "squirrel.shiny", "black_bear.shiny", "crayfish.ghost" -> 0xf7edd6;
            case "sea_otter.warm", "brown_bear.coat_0", "stoat.shiny" -> 0x894426;
            case "sea_otter.pale", "cave_woodrat.buff_grey" -> 0xb59e80;
            case "sea_otter.shiny", "black_bear.coat_2", "manta_ray.chevron_b" -> 0x5e6877;
            case "capybara.warm", "cave_cricket.shiny" -> 0x663025;
            case "capybara.pale", "lava_lizard.ash" -> 0x9d9183;
            case "capybara.shiny", "wolverine.shiny", "garden_snail.shell_1", "squat_lobster.ivory" -> 0xe5ca8d;
            case "black_bear.coat_1", "cave_woodrat.cinnamon", "opossum.shiny" -> 0xbe6231;
            case "black_bear.coat_0", "cave_woodrat.basalt", "lava_lizard.base" -> 0x3e3938;
            case "brown_bear.shiny", "squat_lobster.pearl" -> 0xd1c8b9;
            case "american_pika.shiny", "jaguar.shiny", "maned_wolf.shiny", "springbok.shiny",
                    "manta_ray.black", "lava_lizard.obsidian" -> 0x211f27;
            case "tapir.shiny", "beaver.shiny" -> 0xe9dbc5;
            case "plains_zebra.shiny" -> 0x4c3932;
            case "gemsbok.shiny", "yak.shiny", "dart_frog.golden", "minecraft_axolotl.gold" -> 0xe5aa43;
            case "atlantic_puffin.shiny", "garden_snail.shell_0", "crayfish.rusty" -> 0x915b41;
            case "frostling.shiny", "dart_frog.azureus", "starfish.blue" -> 0x498ace;
            case "pyre_wisp.shiny", "furnace_maw.shiny", "geode_mimic.shiny", "soul_lantern.shiny",
                    "basalt_sentinel.shiny", "starfish.ochre_purple" -> 0xa358cd;
            case "veilwing.shiny", "astral_bell.shiny", "chorus_oracle.shiny", "rift_bound.shiny",
                    "star_weaver.shiny", "sea_slug.skin_3", "flamingo.james", "minecraft_axolotl.lucy" -> 0xf38ba7;
            case "macaw.scarlet", "dart_frog.strawberry", "minecraft_parrot.red_blue" -> 0xde3c2e;
            case "sea_slug.skin_0", "minecraft_axolotl.blue" -> 0x846aca;
            case "sea_slug.skin_1", "dart_frog.yellow_banded", "minecraft_parrot.yellow_blue" -> 0xf3d430;
            case "sea_slug.skin_2", "freshwater_mussel.swan", "minecraft_axolotl.cyan" -> 0xb9e4e7;
            case "pond_snail.shell_1", "squat_lobster.banded", "crayfish.calico" -> 0xaa693f;
            case "crayfish.olive", "minecraft_axolotl.wild" -> 0x84754c;
            case "crayfish.white_river", "tiger.taiga", "minecraft_cat.ragdoll" -> 0xd8c298;
            case "dart_frog.green_black", "minecraft_frog.cold" -> 0x72a54e;
            case "starfish.ochre_orange", "minecraft_cat.red", "minecraft_fox.red" -> 0xdf8030;
            case "minecraft_rabbit.gold" -> 0xe6b568;
            case "minecraft_cat.black" -> 0x55545c;
            case "minecraft_cat.british_shorthair", "minecraft_wolf.ashen" -> 0x7f8ea1;
            case "minecraft_cat.calico", "minecraft_wolf.rusty" -> 0xd59c51;
            case "minecraft_cat.jellie", "minecraft_rabbit.white_splotched", "minecraft_wolf.snowy" -> 0xddd9d1;
            case "minecraft_cat.persian", "minecraft_wolf.pale", "minecraft_wolf.spotted" -> 0xe5d6bb;
            case "minecraft_cat.siamese", "minecraft_rabbit.salt", "minecraft_wolf.striped" -> 0xb2997b;
            case "minecraft_cat.tabby", "minecraft_wolf.woods" -> 0x8a6846;
            case "minecraft_pig.warm", "minecraft_chicken.warm", "minecraft_cow.warm" -> 0xb8562b;
            case "minecraft_pig.cold", "minecraft_chicken.cold" -> 0x63544d;
            case "minecraft_cow.cold" -> 0x996141;
            case "minecraft_frog.warm" -> 0xf2d7c0;
            default -> switch (form) {
                case "white", "snow" -> 0xededed;
                case "orange" -> 0xf9801d;
                case "magenta" -> 0xc74ebd;
                case "light_blue" -> 0x3ab3da;
                case "yellow" -> 0xfed83d;
                case "lime" -> 0x80c71f;
                case "pink" -> 0xf38baa;
                case "gray" -> 0x565e61;
                case "light_gray" -> 0x9d9d97;
                case "cyan" -> 0x169c9c;
                case "purple" -> 0x8932b8;
                case "blue" -> 0x3c54ba;
                case "brown" -> 0x805332;
                case "green" -> 0x5e7c16;
                case "red" -> 0xb02e26;
                case "black", "all_black" -> 0x25232a;
                case "creamy" -> 0xe8cd96;
                case "chestnut" -> 0x994c26;
                case "dark_brown" -> 0x51342a;
                default -> 0;
            };
        };
        if (color == 0) return null;
        int shadow = (color & 0xfcfcfc) >>> 2;
        int light = 0x7f7f7f + ((color & 0xfefefe) >>> 1);
        return new Palette(shadow, color, light, 90);
    }
}
