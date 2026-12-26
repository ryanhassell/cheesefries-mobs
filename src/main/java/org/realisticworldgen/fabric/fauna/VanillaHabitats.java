package org.realisticworldgen.fabric.fauna;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Biome choices for worlds without a planet model. Both arguments are registry paths.
 * The caller checks the biome namespace and the actual site (water depth, floor,
 * shelter, etc.). A biome alone cannot establish that a nest, reef or cave is present.
 */
public final class VanillaHabitats {
    private VanillaHabitats() {}

    private static final Map<String,Set<String>> HABITATS=build();

    public static boolean accepts(String id,String biome) {
        var habitats=HABITATS.get(id);
        return habitats!=null&&biome!=null&&(habitats.contains(biome)||BiomeResidents.includes(biome,id));
    }

    public static Set<String> ids() {return HABITATS.keySet();}

    /** One entry per species, sharing a set when the habitats are identical. */
    private static void add(Map<String,Set<String>> map,String species,String biomes) {
        var choices=Set.of(biomes.split(" "));
        for(String id:species.split(" ")) {
            if(map.putIfAbsent(id,choices)!=null)throw new IllegalStateException("Duplicate habitat for "+id);
        }
    }

    private static Map<String,Set<String>> build() {
        var map=new LinkedHashMap<String,Set<String>>();

        // Grasslands and wooded savanna.
        String plains="plains sunflower_plains";
        String savanna="savanna savanna_plateau windswept_savanna";
        add(map,"bison barn_owl",plains+" meadow");
        add(map,"saiga",plains+" snowy_plains");
        add(map,"pocket_gopher",plains+" savanna");
        add(map,"burrowing_owl",plains+" savanna badlands");
        add(map,"maned_wolf grass_mouse",savanna+" "+plains);
        add(map,"lion elephant giraffe white_rhinoceros wildebeest plains_zebra springbok",savanna);
        add(map,"aardvark african_wild_dog crested_porcupine dung_beetle giant_anteater",savanna);
        add(map,"gerenuk ostrich pangolin secretarybird spotted_hyena termite",savanna);
        add(map,"gemsbok meerkat red_kangaroo harvester_ant",savanna+" badlands desert");
        add(map,"ring_tailed_lemur","savanna savanna_plateau sparse_jungle");

        // Dunes, dry scrub and rocky escarpments.
        String desert="desert badlands eroded_badlands";
        add(map,"fennec sidewinder thorny_devil lesser_egyptian_jerboa",desert);
        add(map,"desert_tortoise texas_horned_lizard greater_roadrunner",desert+" wooded_badlands savanna");
        add(map,"rock_hyrax",savanna+" badlands eroded_badlands wooded_badlands stony_peaks");
        add(map,"canyon_wren","eroded_badlands badlands wooded_badlands stony_peaks windswept_gravelly_hills");
        add(map,"lizard",desert+" savanna wooded_badlands windswept_hills");
        add(map,"dwarf_chameleon","sparse_jungle savanna wooded_badlands");

        // Deciduous woodland, hedges and flower meadows.
        String woods="forest birch_forest old_growth_birch_forest dappled_forest dark_forest";
        String meadow="meadow flower_forest cherry_grove";
        String taiga="taiga old_growth_pine_taiga old_growth_spruce_taiga";
        String boreal=taiga+" snowy_taiga grove";
        add(map,"squirrel woodpecker",woods+" flower_forest "+taiga);
        add(map,"red_deer wild_boar badger",woods+" windswept_forest");
        add(map,"black_bear",woods+" taiga old_growth_pine_taiga");
        add(map,"brown_bear",woods+" "+boreal+" windswept_forest wooded_badlands");
        add(map,"raccoon opossum",woods+" river swamp");
        add(map,"hedgehog robin canary",woods+" "+meadow);
        add(map,"garden_snail earthworm",woods+" "+meadow+" plains");
        add(map,"mole",plains+" meadow flower_forest");
        add(map,"hummingbird puddling_butterflies",meadow+" sunflower_plains jungle");
        add(map,"satin_bowerbird superb_lyrebird","forest dappled_forest dark_forest jungle sparse_jungle");
        add(map,"kakapo","forest dark_forest old_growth_spruce_taiga");
        add(map,"sugar_glider","forest flower_forest dark_forest cherry_grove jungle bamboo_jungle sparse_jungle");

        // Northern forests, tundra and mountains.
        String tundra="snowy_plains ice_spikes snowy_slopes";
        String crags="jagged_peaks stony_peaks frozen_peaks snowy_slopes";
        String hills="windswept_hills windswept_gravelly_hills";
        add(map,"moose",taiga+" snowy_taiga swamp");
        add(map,"sable snowshoe_hare",boreal);
        add(map,"lynx wolverine",boreal+" windswept_forest");
        String polar="frozen_river frozen_ocean deep_frozen_ocean glacier ice_shelf";
        add(map,"stoat",boreal+" "+tundra+" "+hills+" "+polar
                +" windswept_forest jagged_peaks frozen_peaks snowy_beach patterned_ground thermokarst @cold");
        add(map,"frostling",polar+" ice_spikes frozen_peaks snowy_slopes snowy_plains");
        add(map,"snow_monkey","snowy_taiga grove cherry_grove");
        add(map,"reindeer",boreal+" "+tundra);
        add(map,"musk_ox ptarmigan snow_bunting snowy_owl",tundra);
        add(map,"ibex mountain_goat bearded_vulture andean_condor",crags+" "+hills);
        add(map,"american_pika",crags+" meadow windswept_gravelly_hills");
        add(map,"snow_leopard",crags+" grove windswept_hills");
        add(map,"marmot vicuna yak",hills+" meadow snowy_slopes");
        add(map,"bighorn_sheep rock_dove",hills+" stony_peaks badlands eroded_badlands");
        add(map,"pebble_toad","stony_peaks windswept_hills");

        // Tropical forests and canopy.
        String jungle="jungle bamboo_jungle";
        add(map,"gorilla okapi spider_monkey southern_cassowary three_toed_sloth",jungle);
        add(map,"chimpanzee jaguar leafcutter_ant macaw malayan_colugo rhinoceros_hornbill",jungle+" sparse_jungle");
        add(map,"spectacled_flying_fox",jungle+" mangrove_swamp dark_forest cherry_grove");
        add(map,"dart_frog glass_frog",jungle+" mangrove_swamp");
        add(map,"tiger",jungle+" "+taiga+" snowy_taiga");
        add(map,"red_panda","bamboo_jungle windswept_forest grove");
        add(map,"maleo","jungle sparse_jungle beach");

        // Riverbanks and marshes. The water and bank checks distinguish the surface
        // dwellers from submerged animals in the same biome.
        String freshwater="river swamp";
        String wetland="swamp mangrove_swamp";
        String margins="river swamp mangrove_swamp";
        add(map,"duck dragonfly garter_snake star_nosed_mole red_crowned_crane",freshwater+" plains meadow");
        add(map,"beaver",freshwater+" forest birch_forest "+taiga);
        add(map,"river_otter kingfisher heron american_white_pelican",margins);
        add(map,"dipper","river frozen_river");
        add(map,"crocodile hippo capybara gharial shoebill",margins);
        add(map,"african_jacana anaconda fishing_cat common_basilisk",margins+" jungle");
        add(map,"tapir",wetland+" jungle sparse_jungle");
        add(map,"platypus alligator_snapping_turtle australian_lungfish painted_turtle",freshwater);
        add(map,"bluegill catfish crayfish eel freshwater_mussel minnow newt pond_snail shrimp_swarm",freshwater);
        add(map,"brook_trout sculpin sturgeon","river frozen_river");
        add(map,"pike yellow_perch",freshwater+" frozen_river");
        add(map,"archerfish mudskipper",wetland);
        add(map,"manatee",margins+" warm_ocean lukewarm_ocean");

        // Vanilla has no saline inland lakes or thermal oases. Use sheltered
        // warm shallows for brine fauna and fresh pools for pupfish.
        add(map,"pupfish","desert badlands river");
        add(map,"brine_shrimp_swarm upside_down_jellyfish comb_jelly","warm_ocean lukewarm_ocean mangrove_swamp");
        add(map,"flamingo","mangrove_swamp beach swamp");

        // Beaches, intertidal rock and sea ice.
        String coast="beach stony_shore";
        String ice="frozen_ocean deep_frozen_ocean";
        String cold="cold_ocean deep_cold_ocean "+ice;
        add(map,"crab hermit_crab",coast+" "+wetland);
        add(map,"mole_crab","beach");
        add(map,"komodo_dragon marine_iguana",coast);
        add(map,"starfish",coast+" ocean lukewarm_ocean warm_ocean");
        add(map,"adelie_penguin atlantic_puffin","snowy_beach stony_shore");
        add(map,"emperor_penguin",ice);
        add(map,"walrus",ice+" snowy_beach stony_shore");
        add(map,"grey_seal",cold+" snowy_beach stony_shore");
        add(map,"ice_worm",ice+" ice_spikes frozen_peaks");
        add(map,"sea_otter","cold_ocean ocean stony_shore");

        // Reefs, open sea and deep ocean floor.
        String reef="warm_ocean lukewarm_ocean";
        String warm=reef+" deep_lukewarm_ocean";
        String offshore="ocean deep_ocean";
        String deep="deep_ocean deep_cold_ocean deep_lukewarm_ocean deep_frozen_ocean";
        add(map,"midnight_parrotfish peacock_mantis_shrimp reef_shark spotted_garden_eel",reef);
        add(map,"bobbit_worm decorator_crab sea_slug seahorse",reef+" ocean");
        add(map,"manta_ray whale_shark",warm);
        add(map,"cuttlefish flounder octopus","ocean cold_ocean "+reef);
        add(map,"flying_fish sailfish ocean_sunfish",warm+" "+offshore);
        add(map,"herring orca wandering_albatross",cold+" "+offshore);
        add(map,"krill_swarm narwhal",cold);
        add(map,"beluga",cold+" river frozen_river");
        add(map,"whale",cold+" "+offshore+" "+warm);
        add(map,"anglerfish giant_isopod hagfish marine_hatchetfish oarfish yeti_crab_cluster",deep);

        // Flooded caves, roosts and volcanic caves. Sulfur caves are the
        // Overworld analogue for geothermal habitats in Minecraft 26.3.
        String caves="lush_caves dripstone_caves";
        add(map,"blind_cave_fish cave_olm bat_colony cave_swiftlet oilbird",caves);
        add(map,"squat_lobster cave_woodrat","dripstone_caves sulfur_caves");
        add(map,"lava_lizard quicksilver_lurker smoldered embered","sulfur_caves");
        // Species whose entire natural range is in the shared habitat table
        // also need a capped category and a registered type at installation.
        for(var habitat:BiomeResidents.BIOMES.values())
            for(String id:habitat.species())map.putIfAbsent(id,Set.of());
        return Collections.unmodifiableMap(map);
    }
}
