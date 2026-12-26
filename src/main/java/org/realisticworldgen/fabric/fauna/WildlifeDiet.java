package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.realisticworldgen.fabric.CrayfishContent;
import org.realisticworldgen.fabric.KelpForestContent;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.wood.WoodlandContent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Hand-feeding items keyed by the path of each wildlife entity. No changes to wild hunting or foraging. */
public final class WildlifeDiet {
    private WildlifeDiet() {}

    private static final Map<String, List<Item>> DIETS = build();

    public static boolean accepts(String path, ItemStack stack) {
        return !stack.isEmpty() && foods(path).contains(stack.getItem());
    }

    public static boolean supports(String path) {
        return DIETS.containsKey(path);
    }

    public static Set<String> species() {
        return DIETS.keySet();
    }

    public static List<Item> foods(String path) {
        return DIETS.getOrDefault(path, List.of());
    }

    private static Map<String, List<Item>> build() {
        Map<String, List<Item>> diets = new HashMap<>();

        // Grazers and browsers
        add(diets, List.of(Items.WHEAT),
                "bighorn_sheep", "bison", "gemsbok", "giraffe", "ibex", "moose", "mountain_goat", "musk_ox",
                "plains_zebra", "red_kangaroo", "saiga", "springbok", "vicuna", "white_rhinoceros", "wildebeest",
                "yak");
        add(diets, List.of(Items.WHEAT, Items.MOSS_CARPET), "reindeer");
        add(diets, List.of(Items.WHEAT, Items.DANDELION), "american_pika", "marmot", "rock_hyrax");
        add(diets, List.of(Items.WHEAT, Items.SUGAR_CANE), "capybara");
        add(diets, List.of(Items.HAY_BLOCK), "hippo");
        add(diets, List.of(Items.SUGAR_CANE), "elephant");
        add(diets, List.of(Items.ACACIA_LEAVES), "gerenuk");
        add(diets, List.of(Items.OAK_LEAVES, Items.JUNGLE_LEAVES), "malayan_colugo", "okapi", "three_toed_sloth");
        add(diets, List.of(Items.STICK, Items.OAK_LOG), "beaver");
        add(diets, List.of(Items.BAMBOO), "gorilla");
        add(diets, List.of(Items.BAMBOO, Items.SWEET_BERRIES), "red_panda");
        add(diets, List.of(Items.APPLE), "red_deer", "snow_monkey");
        add(diets, List.of(Items.APPLE, Items.CARROT), "crested_porcupine", "tapir");
        add(diets, List.of(Items.CARROT, Items.DANDELION), "garden_snail", "snowshoe_hare");
        add(diets, List.of(Items.CARROT, Items.BEETROOT), "pocket_gopher");
        add(diets, List.of(Items.CARROT, Items.POTATO, Items.BEETROOT, Items.OAK_SAPLING, WildBoarContent.TRUFFLE),
                "wild_boar");
        add(diets, List.of(Items.CACTUS_FLOWER), "desert_tortoise");

        // Fruit, flowers and seeds
        add(diets, List.of(Items.SWEET_BERRIES), "opossum");
        add(diets, List.of(Items.SWEET_BERRIES, Items.GLOW_BERRIES), "cave_woodrat", "oilbird");
        add(diets, List.of(Items.SWEET_BERRIES, SmallFaunaContent.EARTHWORM_ITEM), "bat_colony");
        add(diets, List.of(Items.SWEET_BERRIES, Items.WHEAT_SEEDS, SmallFaunaContent.EARTHWORM_ITEM),
                "canyon_wren", "robin");
        add(diets, List.of(Items.SWEET_BERRIES, Items.WHEAT_SEEDS), "ptarmigan");
        add(diets, List.of(Items.APPLE, Items.MELON_SLICE),
                "chimpanzee", "rhinoceros_hornbill", "ring_tailed_lemur", "satin_bowerbird", "southern_cassowary",
                "spectacled_flying_fox", "spider_monkey");
        add(diets, List.of(Items.APPLE, Items.PUMPKIN_SEEDS), "kakapo", "macaw");
        add(diets, List.of(Items.PUMPKIN_SEEDS, Items.APPLE, Items.OAK_SAPLING, WoodlandContent.SPRUCE_CONE),
                "squirrel");
        add(diets, List.of(Items.HONEY_BOTTLE, Items.HONEYCOMB, Items.SWEET_BERRIES,
                Items.GLOW_BERRIES, Items.APPLE, Items.MELON_SLICE),
                "sugar_glider");
        add(diets, List.of(Items.DANDELION, Items.POPPY), "hummingbird", "puddling_butterflies");
        add(diets, List.of(Items.WHEAT_SEEDS),
                "african_jacana", "canary", "harvester_ant", "lesser_egyptian_jerboa", "rock_dove", "snow_bunting");
        add(diets, List.of(Items.WHEAT_SEEDS, Items.BEETROOT_SEEDS), "duck", "maleo", "ostrich");
        add(diets, List.of(Items.WHEAT_SEEDS, Items.PUMPKIN_SEEDS), "grass_mouse");
        add(diets, List.of(Items.OAK_LEAVES, Items.ACACIA_LEAVES), "leafcutter_ant");
        add(diets, List.of(Items.OAK_LOG, Items.STICK), "termite");
        add(diets, List.of(Items.LEAF_LITTER), "earthworm");
        add(diets, List.of(Items.BROWN_MUSHROOM), "cave_cricket", "dung_beetle");

        // Predators and omnivores
        add(diets, List.of(Items.HONEY_BOTTLE, Items.HONEYCOMB, Items.SALMON,
                Items.COOKED_SALMON, Items.SWEET_BERRIES, Items.GLOW_BERRIES),
                "black_bear", "brown_bear");
        add(diets, List.of(Items.BEEF, Items.MUTTON),
                "african_wild_dog", "jaguar", "lion", "spotted_hyena", "tiger");
        add(diets, List.of(Items.RABBIT, Items.CHICKEN), "stoat");
        add(diets, List.of(Items.SWEET_BERRIES, Items.GLOW_BERRIES), "frostling");
        add(diets, List.of(Items.BEEF, Items.CHICKEN), "andean_condor", "komodo_dragon", "wolverine");
        add(diets, List.of(Items.CHICKEN), "sable");
        add(diets, List.of(Items.CHICKEN, Items.COD), "alligator_snapping_turtle", "crocodile");
        add(diets, List.of(Items.CHICKEN, Items.RABBIT),
                "anaconda", "barn_owl", "burrowing_owl", "fennec", "greater_roadrunner", "lynx", "secretarybird",
                "sidewinder", "snowy_owl");
        add(diets, List.of(Items.RABBIT, Items.MUTTON), "snow_leopard");
        add(diets, List.of(Items.BONE), "bearded_vulture");
        add(diets, List.of(Items.CHICKEN, Items.SWEET_BERRIES), "maned_wolf");
        add(diets, List.of(Items.CHICKEN, Items.SWEET_BERRIES, SmallFaunaContent.EARTHWORM_ITEM), "badger");
        add(diets, List.of(Items.COD, Items.SWEET_BERRIES), "raccoon");
        add(diets, List.of(Items.COOKED_CHICKEN, SmallFaunaContent.EARTHWORM_ITEM), "hedgehog");
        add(diets, List.of(Items.EGG, Items.BROWN_EGG, Items.BLUE_EGG, SmallFaunaContent.EARTHWORM_ITEM), "meerkat");
        add(diets, List.of(Items.COD, Items.CHICKEN), "garter_snake");
        add(diets, List.of(Items.SLIME_BALL, SmallFaunaContent.EARTHWORM_ITEM),
                "cave_olm", "cave_swiftlet", "dart_frog", "dragonfly", "glass_frog", "mole", "newt", "pebble_toad",
                "star_nosed_mole");
        add(diets, List.of(Items.SLIME_BALL, SmallFaunaContent.EARTHWORM_ITEM, Items.EGG),
                "common_basilisk", "dwarf_chameleon", "lava_lizard", "lizard");
        add(diets, List.of(Items.SLIME_BALL, WorldgenContent.TERMITES, SmallFaunaContent.EARTHWORM_ITEM),
                "aardvark", "giant_anteater", "pangolin", "texas_horned_lizard", "thorny_devil");
        add(diets, List.of(Items.SLIME_BALL, Items.SWEET_BERRIES, SmallFaunaContent.EARTHWORM_ITEM),
                "superb_lyrebird", "woodpecker");

        // Aquatic plants and plankton
        add(diets, List.of(Items.SEAGRASS, Items.KELP, Items.DRIED_KELP), "marine_iguana");
        add(diets, List.of(Items.SEAGRASS, Items.KELP),
                "hermit_crab", "manatee", "midnight_parrotfish", "pond_snail", "sea_slug");
        add(diets, List.of(Items.SEAGRASS, Items.DRIED_KELP),
                "brine_shrimp_swarm", "freshwater_mussel", "krill_swarm", "mole_crab", "shrimp_swarm");
        add(diets, List.of(Items.DRIED_KELP), "ice_worm");
        add(diets, List.of(Items.SEAGRASS, Items.WHEAT_SEEDS), "flamingo", "minnow", "pupfish");
        add(diets, List.of(Items.SEAGRASS, Items.COD),
                "crab", "decorator_crab", "mudskipper", "painted_turtle");
        add(diets, List.of(Items.SEAGRASS, Items.COD, SmallFaunaContent.EARTHWORM_ITEM), "crayfish");

        // Fish and shellfish
        add(diets, List.of(Items.COD, Items.SALMON, CrayfishContent.RAW_CRAYFISH), "river_otter");
        add(diets, List.of(Items.COD, Items.SALMON, KelpForestContent.SEA_URCHIN.asItem()), "sea_otter");
        add(diets, List.of(Items.COD, Items.SALMON),
                "adelie_penguin", "american_white_pelican", "anglerfish", "atlantic_puffin", "australian_lungfish",
                "beluga", "catfish", "eel", "emperor_penguin", "fishing_cat", "gharial", "grey_seal", "heron",
                "kingfisher", "narwhal", "orca", "pike", "reef_shark", "sailfish", "shoebill", "sturgeon",
                "wandering_albatross");
        add(diets, List.of(Items.COD, SmallFaunaContent.EARTHWORM_ITEM), "dipper", "platypus");
        add(diets, List.of(Items.COD),
                "bobbit_worm", "giant_isopod", "hagfish", "sculpin", "squat_lobster", "starfish", "walrus",
                "yeti_crab_cluster");
        add(diets, List.of(Items.COD, Items.WHEAT_SEEDS), "red_crowned_crane");
        add(diets, List.of(Items.COD, Items.TROPICAL_FISH),
                "cuttlefish", "flounder", "manta_ray", "oarfish", "ocean_sunfish", "octopus",
                "peacock_mantis_shrimp", "whale", "whale_shark");
        add(diets, List.of(Items.TROPICAL_FISH),
                "comb_jelly", "flying_fish", "herring", "marine_hatchetfish", "seahorse", "spotted_garden_eel",
                "upside_down_jellyfish");
        add(diets, List.of(Items.COD, Items.SLIME_BALL, SmallFaunaContent.EARTHWORM_ITEM),
                "archerfish", "blind_cave_fish", "bluegill", "brook_trout", "yellow_perch");

        add(diets, List.of(Items.BLAZE_POWDER), "pyre_wisp");
        add(diets, List.of(Items.MAGMA_CREAM), "furnace_maw");
        add(diets, List.of(Items.QUARTZ), "geode_mimic");
        add(diets, List.of(Items.SOUL_SOIL), "soul_lantern");
        add(diets, List.of(Items.BASALT), "basalt_sentinel");
        add(diets, List.of(Items.CHORUS_FRUIT), "veilwing");
        add(diets, List.of(Items.POPPED_CHORUS_FRUIT), "astral_bell");
        add(diets, List.of(Items.CHORUS_FRUIT), "chorus_oracle");
        add(diets, List.of(Items.CHORUS_FRUIT), "rift_bound");
        add(diets, List.of(Items.CHORUS_FLOWER), "star_weaver");
        return Map.copyOf(diets);
    }

    private static void add(Map<String, List<Item>> diets, List<Item> foods, String... paths) {
        for (String path : paths) {
            if (diets.putIfAbsent(path, foods) != null) {
                throw new IllegalStateException("Duplicate wildlife diet for " + path);
            }
        }
    }
}
