package org.realisticworldgen.fabric.fauna;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** MORE FAUNA MF-G0f. The one place the twenty MORE-FAUNA animals are registered from, beside {@link BigFaunaContent}:
 *  {@link #register()} is called from {@code WorldgenContent.register()} and {@link #registerAttributes()} from
 *  {@code RealisticWorldgen}, so the in-memory tests see the entities too, and {@link #registerSpawns()} from
 *  {@code RealisticWorldgen} after the attributes. All three are EMPTY of animals: each has one {@code // SLOT <id> (MF-B<n>)}
 *  line per animal, and a B card writes its line under its own slot so twenty merges never touch the same hunk.
 *
 *  <b>The B-card rule.</b> A behaviour card (MF-B&lt;n&gt;) registers its entity type, its attributes and its spawn egg from its own
 *  {@code <Animal>Content}, with ONE line under its SLOT in each of the three methods below (a call to that class's
 *  {@code register()}, {@code registerAttributes()} and {@code registerSpawns()}). It does NOT turn the animal on. Everything a player could meet stays dark until
 *  the install card (MF-I&lt;n&gt;) lists the id in {@link #LIVE}: the B card gates its {@code addSpawn}, its stock row
 *  (a water row in {@link MoreFaunaRows}, joined by {@link MoreFaunaRows#liveRows()}; a land row in its {@code LandStock} slot,
 *  which {@code LandStock} gates itself) and its egg's creative-tab entry on {@link #live(String)},
 *  and binds its stock row's type with {@link MoreFaunaRows#bind} (never {@code SmallFaunaStock.bind}, which refuses a row that is
 *  not in the table, as a dark row is not). The install card adds its {@code // LIVE <id> (MF-I<n>)} line to {@link #LIVE} and its
 *  {@code renderer(...)} line to {@code MoreFaunaClient}, and {@code MoreFaunaCoverageTests} fails a landing where a live id has
 *  no renderer, so an animal can never be spawned into a world that cannot draw it. */
public final class MoreFaunaContent {
    private MoreFaunaContent() {}

    /** The animals' ids (also their entity registry paths and their {@code FoodWeb} ids): land runs 1 and 2, then the water
     *  animals of runs 3 and 4. */
    public static final List<String> ALL=List.of(
            "red_deer","wild_boar","badger","raccoon","lynx","snowshoe_hare","desert_tortoise","meerkat","rock_hyrax","vicuna",
            "beluga","manta_ray","dragonfly","red_panda","opossum","wolverine","stoat","frostling","ring_tailed_lemur","gorilla","chimpanzee","spider_monkey","plains_zebra","springbok","gerenuk","gemsbok","secretarybird","spotted_hyena","aardvark","crested_porcupine","african_wild_dog","maned_wolf","grass_mouse","satin_bowerbird","superb_lyrebird","three_toed_sloth","malayan_colugo","spectacled_flying_fox","southern_cassowary","kakapo","rhinoceros_hornbill","jaguar","leafcutter_ant","shoebill","common_basilisk","gharial","american_white_pelican","alligator_snapping_turtle","australian_lungfish","red_crowned_crane","fishing_cat","glass_frog","african_jacana","bearded_vulture","american_pika","mountain_goat","atlantic_puffin","star_nosed_mole","texas_horned_lizard","thorny_devil","greater_roadrunner","lesser_egyptian_jerboa","oarfish","ocean_sunfish","midnight_parrotfish","marine_hatchetfish","peacock_mantis_shrimp","decorator_crab","bobbit_worm","sailfish","wandering_albatross","capybara","tapir","anaconda","komodo_dragon","tiger","okapi","yak","red_kangaroo","whale_shark","spotted_garden_eel","reef_shark","hagfish","anglerfish","cuttlefish","sturgeon","pike","freshwater_mussel","manatee");

    /** The ids that are ON: empty until an install card lists its animal. One line per animal, appended by its install card:
     *  {@code ids.add("red_deer"); // LIVE red_deer (MF-I1)}. Every id must be one of {@link #ALL}. */
    public static final Set<String> LIVE=live();

    private static Set<String> live() {
        var ids=new LinkedHashSet<String>();
        // One line per animal, appended by its install card (MF-I<n>).
        ids.add("badger"); // LIVE badger (MF-I3)
        ids.add("raccoon"); // LIVE raccoon (MF-I4)
        ids.add("red_deer"); // LIVE red_deer (MF-I1)
        ids.add("beluga"); // LIVE beluga (MF-I11)
        ids.add("hagfish"); // LIVE hagfish (MF-I14)
        ids.add("sturgeon"); // LIVE sturgeon (MF-I17)
        ids.add("pike"); // LIVE pike (MF-I18)
        ids.add("freshwater_mussel"); // LIVE freshwater_mussel (MF-I19)
        ids.add("wild_boar"); // LIVE wild_boar (MF-I2)
        ids.add("desert_tortoise"); // LIVE desert_tortoise (MF-I7)
        ids.add("lynx"); // LIVE lynx (MF-I5)
        ids.add("snowshoe_hare"); // LIVE snowshoe_hare (MF-I6)
        ids.add("meerkat"); // LIVE meerkat (MF-I8)
        ids.add("rock_hyrax"); // LIVE rock_hyrax (MF-I9)
        ids.add("vicuna"); // LIVE vicuna (MF-I10)
        ids.add("whale_shark");
        ids.add("red_kangaroo");
        ids.add("yak");
        ids.add("okapi");
        ids.add("tiger");
        ids.add("komodo_dragon");
        ids.add("anaconda");
        ids.add("tapir");
        ids.add("capybara");
        ids.add("wandering_albatross");
        ids.add("sailfish");
        ids.add("bobbit_worm");
        ids.add("decorator_crab");
        ids.add("peacock_mantis_shrimp");
        ids.add("midnight_parrotfish");
        ids.add("marine_hatchetfish");
        ids.add("ocean_sunfish");
        ids.add("oarfish");
        ids.add("lesser_egyptian_jerboa");
        ids.add("greater_roadrunner");
        ids.add("thorny_devil");
        ids.add("texas_horned_lizard");
        ids.add("star_nosed_mole");
        ids.add("atlantic_puffin");
        ids.add("mountain_goat");
        ids.add("american_pika");
        ids.add("bearded_vulture");
        ids.add("african_jacana");
        ids.add("glass_frog");
        ids.add("fishing_cat");
        ids.add("red_crowned_crane");
        ids.add("australian_lungfish");
        ids.add("alligator_snapping_turtle");
        ids.add("american_white_pelican");
        ids.add("gharial");
        ids.add("common_basilisk");
        ids.add("shoebill");
        ids.add("leafcutter_ant");
        ids.add("jaguar");
        ids.add("rhinoceros_hornbill");
        ids.add("kakapo");
        ids.add("southern_cassowary");
        ids.add("spectacled_flying_fox");
        ids.add("malayan_colugo");
        ids.add("three_toed_sloth");
        ids.add("superb_lyrebird");
        ids.add("satin_bowerbird");
        ids.add("grass_mouse");
        ids.add("maned_wolf");
        ids.add("african_wild_dog");
        ids.add("crested_porcupine");
        ids.add("aardvark");
        ids.add("spotted_hyena");
        ids.add("secretarybird");
        ids.add("gemsbok");
        ids.add("gerenuk");
        ids.add("springbok");
        ids.add("plains_zebra");
        ids.add("spider_monkey");
        ids.add("chimpanzee");
        ids.add("gorilla");
        ids.add("ring_tailed_lemur");
        ids.add("opossum");
        ids.add("wolverine");
        ids.add("stoat");
        ids.add("frostling");
        ids.add("red_panda");
        ids.add("dragonfly");
        ids.add("spotted_garden_eel");
        ids.add("manta_ray"); // LIVE manta_ray (MF-I12)
        ids.add("reef_shark"); // LIVE reef_shark (MF-I13)
        ids.add("anglerfish"); // LIVE anglerfish (MF-I15)
        ids.add("manatee"); // LIVE manatee (MF-I20)
        ids.add("cuttlefish"); // LIVE cuttlefish (MF-I16)
        return Collections.unmodifiableSet(ids);
    }

    /** Whether the animal of this id is on: its install card has listed it. An unlisted (or unknown) id is dark. */
    public static boolean live(String id) {
        return id!=null&&LIVE.contains(id);
    }

    /** Called from {@code WorldgenContent.register()}. One line per animal under its own SLOT, written by its behaviour card: a
     *  call to its {@code <Animal>Content.register()}, which returns early when its type is already registered. */
    public static void register() {
        // SLOT red_deer (MF-B1)
        RedDeerContent.register();

        // SLOT wild_boar (MF-B2)
        WildBoarContent.register();

        // SLOT badger (MF-B3)
        BadgerContent.register();

        // SLOT raccoon (MF-B4)
        RaccoonContent.register();

        // SLOT lynx (MF-B5)
        LynxContent.register();

        // SLOT snowshoe_hare (MF-B6)
        SnowshoeHareContent.register();

        // SLOT desert_tortoise (MF-B7)
        DesertTortoiseContent.register();

        // SLOT meerkat (MF-B8)
        MeerkatContent.register();

        // SLOT rock_hyrax (MF-B9)
        RockHyraxContent.register();

        // SLOT vicuna (MF-B10)
        VicunaContent.register();

        // SLOT beluga (MF-B11)
        BelugaContent.register();

        // SLOT manta_ray (MF-B12)
        MantaRayContent.register();
        NautilusReef.register();
        WhaleSharkContent.register();
        KangarooContent.register();
        BighornContent.register();
        YakContent.register();
        OkapiContent.register();
        TigerContent.register();
        KomodoContent.register();
        AnacondaContent.register();
        TapirContent.register();
        CapybaraContent.register();
        AlbatrossContent.register();
        SailfishContent.register();
        BobbitWormContent.register();
        DecoratorCrabContent.register();
        MantisShrimpContent.register();
        ParrotfishContent.register();
        HatchetfishContent.register();
        SunfishContent.register();
        OarfishContent.register();
        JerboaContent.register();
        RoadrunnerContent.register();
        ThornyDevilContent.register();
        HornedLizardContent.register();
        StarMoleContent.register();
        PuffinContent.register();
        MountainGoatContent.register();
        PikaContent.register();
        VultureContent.register();
        JacanaContent.register();
        GlassFrogContent.register();
        FishingCatContent.register();
        CraneContent.register();
        LungfishContent.register();
        SnapperContent.register();
        PelicanContent.register();
        GharialContent.register();
        BasiliskContent.register();
        ShoebillContent.register();
        LeafcutterContent.register();
        JaguarContent.register();
        HornbillContent.register();
        KakapoContent.register();
        CassowaryContent.register();
        FlyingFoxContent.register();
        ColugoContent.register();
        SlothContent.register();
        LyrebirdContent.register();
        BowerbirdContent.register();
        GrassMouseContent.register();
        ManedWolfContent.register();
        WildDogContent.register();
        PorcupineContent.register();
        AardvarkContent.register();
        HyenaContent.register();
        SecretarybirdContent.register();
        GemsbokContent.register();
        GerenukContent.register();
        SpringbokContent.register();
        PlainsZebraContent.register();
        SpiderMonkeyContent.register();
        ChimpanzeeContent.register();
        GorillaContent.register();
        RingTailedLemurContent.register();
        OpossumContent.register();
        WolverineContent.register();
        StoatContent.register();
        FrostlingContent.register();
        RedPandaContent.register();
        DragonflyContent.register();
        GardenEelContent.register();

        // SLOT reef_shark (MF-B13)
        ReefSharkContent.register();

        // SLOT hagfish (MF-B14)
        HagfishContent.register();

        // SLOT anglerfish (MF-B15)
        AnglerfishContent.register();

        // SLOT cuttlefish (MF-B16)
        CuttlefishContent.register();

        // SLOT sturgeon (MF-B17)
        SturgeonContent.register();

        // SLOT pike (MF-B18)
        PikeContent.register();

        // SLOT freshwater_mussel (MF-B19)
        FreshwaterMusselContent.register();

        // SLOT manatee (MF-B20)
        ManateeContent.register();

    }
    /** Called from {@code RealisticWorldgen}'s initializer. One line per animal under its own SLOT, written by its behaviour card. */
    public static void registerAttributes() {
        // SLOT red_deer (MF-B1)
        RedDeerContent.registerAttributes();

        // SLOT wild_boar (MF-B2)
        WildBoarContent.registerAttributes();

        // SLOT badger (MF-B3)
        BadgerContent.registerAttributes();

        // SLOT raccoon (MF-B4)
        RaccoonContent.registerAttributes();

        // SLOT lynx (MF-B5)
        LynxContent.registerAttributes();

        // SLOT snowshoe_hare (MF-B6)
        SnowshoeHareContent.registerAttributes();

        // SLOT desert_tortoise (MF-B7)
        DesertTortoiseContent.registerAttributes();

        // SLOT meerkat (MF-B8)
        MeerkatContent.registerAttributes();

        // SLOT rock_hyrax (MF-B9)
        RockHyraxContent.registerAttributes();

        // SLOT vicuna (MF-B10)
        VicunaContent.registerAttributes();

        // SLOT beluga (MF-B11)
        BelugaContent.registerAttributes();

        // SLOT manta_ray (MF-B12)
        MantaRayContent.registerAttributes();
        WhaleSharkContent.registerAttributes();
        KangarooContent.registerAttributes();
        BighornContent.registerAttributes();
        YakContent.registerAttributes();
        OkapiContent.registerAttributes();
        TigerContent.registerAttributes();
        KomodoContent.registerAttributes();
        AnacondaContent.registerAttributes();
        TapirContent.registerAttributes();
        CapybaraContent.registerAttributes();
        AlbatrossContent.registerAttributes();
        SailfishContent.registerAttributes();
        BobbitWormContent.registerAttributes();
        DecoratorCrabContent.registerAttributes();
        MantisShrimpContent.registerAttributes();
        ParrotfishContent.registerAttributes();
        HatchetfishContent.registerAttributes();
        SunfishContent.registerAttributes();
        OarfishContent.registerAttributes();
        JerboaContent.registerAttributes();
        RoadrunnerContent.registerAttributes();
        ThornyDevilContent.registerAttributes();
        HornedLizardContent.registerAttributes();
        StarMoleContent.registerAttributes();
        PuffinContent.registerAttributes();
        MountainGoatContent.registerAttributes();
        PikaContent.registerAttributes();
        VultureContent.registerAttributes();
        JacanaContent.registerAttributes();
        GlassFrogContent.registerAttributes();
        FishingCatContent.registerAttributes();
        CraneContent.registerAttributes();
        LungfishContent.registerAttributes();
        SnapperContent.registerAttributes();
        PelicanContent.registerAttributes();
        GharialContent.registerAttributes();
        BasiliskContent.registerAttributes();
        ShoebillContent.registerAttributes();
        LeafcutterContent.registerAttributes();
        JaguarContent.registerAttributes();
        HornbillContent.registerAttributes();
        KakapoContent.registerAttributes();
        CassowaryContent.registerAttributes();
        FlyingFoxContent.registerAttributes();
        ColugoContent.registerAttributes();
        SlothContent.registerAttributes();
        LyrebirdContent.registerAttributes();
        BowerbirdContent.registerAttributes();
        GrassMouseContent.registerAttributes();
        ManedWolfContent.registerAttributes();
        WildDogContent.registerAttributes();
        PorcupineContent.registerAttributes();
        AardvarkContent.registerAttributes();
        HyenaContent.registerAttributes();
        SecretarybirdContent.registerAttributes();
        GemsbokContent.registerAttributes();
        GerenukContent.registerAttributes();
        SpringbokContent.registerAttributes();
        PlainsZebraContent.registerAttributes();
        SpiderMonkeyContent.registerAttributes();
        ChimpanzeeContent.registerAttributes();
        GorillaContent.registerAttributes();
        RingTailedLemurContent.registerAttributes();
        OpossumContent.registerAttributes();
        WolverineContent.registerAttributes();
        StoatContent.registerAttributes();
        FrostlingContent.registerAttributes();
        RedPandaContent.registerAttributes();
        DragonflyContent.registerAttributes();
        GardenEelContent.registerAttributes();

        // SLOT reef_shark (MF-B13)
        ReefSharkContent.registerAttributes();

        // SLOT hagfish (MF-B14)
        HagfishContent.registerAttributes();

        // SLOT anglerfish (MF-B15)
        AnglerfishContent.registerAttributes();

        // SLOT cuttlefish (MF-B16)
        CuttlefishContent.registerAttributes();

        // SLOT sturgeon (MF-B17)
        SturgeonContent.registerAttributes();

        // SLOT pike (MF-B18)
        PikeContent.registerAttributes();

        // SLOT freshwater_mussel (MF-B19)
        // freshwater_mussel: no attributes (a non-living Crawler has no health, speed or goals)

        // SLOT manatee (MF-B20)
        ManateeContent.registerAttributes();

    }
    /** Called from {@code RealisticWorldgen}'s initializer after {@link #registerAttributes()}. One line per animal under its own
     *  SLOT, written by its behaviour card: a call to its {@code <Animal>Content.registerSpawns()}, the only place its
     *  {@code addSpawn} lives, behind {@link #live(String)} (a dark animal adds nothing to any biome list). */
    public static void registerSpawns() {
        // SLOT red_deer (MF-B1)
        StarMoleContent.registerSpawns();
        RedDeerContent.registerSpawns();

        // SLOT wild_boar (MF-B2)
        WildBoarContent.registerSpawns();

        // SLOT badger (MF-B3)
        BadgerContent.registerSpawns();

        // SLOT raccoon (MF-B4)
        RaccoonContent.registerSpawns();

        // SLOT lynx (MF-B5)
        LynxContent.registerSpawns();

        // SLOT snowshoe_hare (MF-B6)
        SnowshoeHareContent.registerSpawns();

        // SLOT desert_tortoise (MF-B7)
        DesertTortoiseContent.registerSpawns();
        AardvarkContent.registerSpawns();

        // SLOT meerkat (MF-B8)
        MeerkatContent.registerSpawns();

        // SLOT rock_hyrax (MF-B9)
        RockHyraxContent.registerSpawns();

        // SLOT vicuna (MF-B10)
        VicunaContent.registerSpawns();

        // SLOT beluga (MF-B11)
        BelugaContent.registerSpawns();

        // SLOT manta_ray (MF-B12)
        MantaRayContent.registerSpawns();

        // SLOT reef_shark (MF-B13)
        ReefSharkContent.registerSpawns();

        // SLOT hagfish (MF-B14)

        // SLOT anglerfish (MF-B15)
        AnglerfishContent.registerSpawns();

        // SLOT cuttlefish (MF-B16)

        // SLOT sturgeon (MF-B17)
        SturgeonContent.registerSpawns();

        // SLOT pike (MF-B18)
        // none: the pike spawns through the stock row (MoreFaunaRows), never a biome list

        // SLOT freshwater_mussel (MF-B19)
        // freshwater_mussel: no addSpawn (stocked near the player by MoreFaunaRows, never a biome list)

        // SLOT manatee (MF-B20)
        ManateeContent.registerSpawns();

    }
}
