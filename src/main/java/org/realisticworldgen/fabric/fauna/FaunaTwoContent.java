package org.realisticworldgen.fabric.fauna;

/** SMALL FAUNA 2 (SF2-1a). The one place program 2 and 3's animals are registered from, beside {@link SmallFaunaContent}: its
 *  {@link #register()} and {@link #registerAttributes()} are called from the end of {@code SmallFaunaContent.register()} and
 *  {@code registerAttributes()}, so the in-memory tests see the entities too.
 *
 *  SF2-1a wrote every animal's SLOT in advance: one empty method for its registry lines and one for its attribute lines, each
 *  opened by a {@code // SLOT <id> (SF2-<n>)} comment and separated from the next by a blank line, so the thirty animal cards that
 *  land after it each change their own hunk and never the same lines. An animal's card fills ONLY its two methods (it ends its
 *  register method with {@code SmallFaunaStock.bind(typeId, TYPE)}, which hands the stock its animal); the slot's id is the
 *  animal's registry path and its stock row's id ({@link FaunaTwoRows}). */
public final class FaunaTwoContent {
    private FaunaTwoContent() {}

    /** Called from the end of {@link SmallFaunaContent#register()}. */
    public static void register() {
        DipperContent.register(); // PF-W1B: the prospecting dipper (its stock row is ProspectingRows')
        robin();
        hedgehog();
        mole();
        pocketGopher();
        AntContent.register();
        gardenSnail();
        pondSnail();
        garterSnake();
        kingfisher();
        hummingbird();
        canyonWren();
        burrowingOwl();
        HuntingOwls.register();
        ptarmigan();
        swiftletFlock();
        buntingFlock();
        RockDoveContent.register();
        MacawContent.register();
        CaveColonyContent.register();
        ButterflyContent.register();
        MaleoContent.register();
        krillSwarm();
        brineShrimpSwarm();
        iceWorm();
        moleCrab();
        starfish();
        seahorse();
        seaSlug();
        octopus();
        yetiCrabCluster();
        combJelly();
        flamingo();
        pupfish();
        fennec();
        sidewinder();
        dartFrog();
        pebbleToad();
        dwarfChameleon();
        snowMonkey();
    }
    /** Called from the end of {@link SmallFaunaContent#registerAttributes()}. */
    public static void registerAttributes() {
        DipperContent.registerAttributes();
        robinAttributes();
        hedgehogAttributes();
        moleAttributes();
        pocketGopherAttributes();
        gardenSnailAttributes();
        pondSnailAttributes();
        garterSnakeAttributes();
        kingfisherAttributes();
        hummingbirdAttributes();
        canyonWrenAttributes();
        burrowingOwlAttributes();
        HuntingOwls.attributes();
        ptarmiganAttributes();
        swiftletFlockAttributes();
        buntingFlockAttributes();
        RockDoveContent.registerAttributes();
        MacawContent.registerAttributes();
        CaveColonyContent.registerAttributes();
        ButterflyContent.registerAttributes();
        MaleoContent.registerAttributes();
        krillSwarmAttributes();
        brineShrimpSwarmAttributes();
        iceWormAttributes();
        moleCrabAttributes();
        starfishAttributes();
        seahorseAttributes();
        seaSlugAttributes();
        octopusAttributes();
        yetiCrabClusterAttributes();
        combJellyAttributes();
        flamingoAttributes();
        pupfishAttributes();
        fennecAttributes();
        sidewinderAttributes();
        dartFrogAttributes();
        pebbleToadAttributes();
        dwarfChameleonAttributes();
        snowMonkeyAttributes();
    }

    // SLOT robin (SF2-10): the type, egg and registration live in RobinContent (this class must load without a bootstrapped game)
    static void robin() {RobinContent.register();}
    static void robinAttributes() {RobinContent.registerAttributes();}

    // SLOT hedgehog (SF2-11)
    /** 2.1: a hitbox of .45 by .35 (8 texels long, .6 fox). MISC, as every stocked type (ABUNDANCE): the stock puts it down, never
     *  vanilla's spawner. Names are spelled out in full so this hunk adds no import line. */
    public static final net.minecraft.world.entity.EntityType<Hedgehog> HEDGEHOG=net.minecraft.world.entity.EntityType.Builder
            .of(Hedgehog::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.45F,.35F).eyeHeight(.25F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"hedgehog")));
    /** 2.0.5: no raw item, no bucket; a spawn egg only. */
    public static final net.minecraft.world.item.Item HEDGEHOG_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"hedgehog_spawn_egg")))
                    .spawns(HEDGEHOG).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void hedgehog() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"hedgehog"),HEDGEHOG);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"hedgehog_spawn_egg"),HEDGEHOG_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(HEDGEHOG_SPAWN_EGG));
        // Put down by the stock at a hedge edge at night; an egg or a command may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(HEDGEHOG,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,Hedgehog::checkSpawnRules);
        SmallFaunaStock.bind("hedgehog",HEDGEHOG);
    }
    static void hedgehogAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(HEDGEHOG,Hedgehog.createAttributes());
    }

    // PF-D2c: the pocket gopher's mound block and entity live in GopherContent (this class must load without a bootstrapped game)
    static void pocketGopher() {GopherContent.register();}
    static void pocketGopherAttributes() {GopherContent.registerAttributes();}

    // SLOT mole (SF2-12)
    static void mole() {MoleContent.register();}
    static void moleAttributes() {MoleContent.registerAttributes();}

    // SLOT garden_snail (SF2-13)
    static void gardenSnail() {SnailContent.registerGarden();}
    static void gardenSnailAttributes() {}

    // SLOT pond_snail (SF2-13)
    static void pondSnail() {SnailContent.registerPond();}
    static void pondSnailAttributes() {}

    // SLOT garter_snake (SF2-14)
    /** 2.1: a hitbox of .4 by .15 (24 texels long, 1.8 cod). MISC, as every stocked type (ABUNDANCE): the stock puts it down, never
     *  vanilla's spawner. Names are spelled out in full so this hunk adds no import line. */
    public static final net.minecraft.world.entity.EntityType<GarterSnake> GARTER_SNAKE=net.minecraft.world.entity.EntityType.Builder
            .of(GarterSnake::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.4F,.15F).eyeHeight(.1F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"garter_snake")));
    /** 2.0.5: no raw item, no bucket (a snake in a bucket does not make sense here); a spawn egg only. */
    public static final net.minecraft.world.item.Item GARTER_SNAKE_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"garter_snake_spawn_egg")))
                    .spawns(GARTER_SNAKE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void garterSnake() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"garter_snake"),GARTER_SNAKE);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"garter_snake_spawn_egg"),GARTER_SNAKE_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(GARTER_SNAKE_SPAWN_EGG));
        // Put down by the stock on dry ground by a pond; an egg or a command may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(GARTER_SNAKE,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,GarterSnake::checkSpawnRules);
        SmallFaunaStock.bind("garter_snake",GARTER_SNAKE);
    }
    static void garterSnakeAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(GARTER_SNAKE,GarterSnake.createAttributes());
    }

    // SLOT kingfisher (SF2-15)
    /** 2.1: a hitbox of .3 by .3 (6 texels of body and a 3-texel bill). MISC, as every stocked type (ABUNDANCE): the stock puts it down,
     *  never vanilla's spawner. Names are spelled out in full so this hunk adds no import line. */
    public static final net.minecraft.world.entity.EntityType<Kingfisher> KINGFISHER=net.minecraft.world.entity.EntityType.Builder
            .of(Kingfisher::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.3F,.3F).eyeHeight(.22F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"kingfisher")));
    /** 2.0.5: no raw item, no bucket (a bird does not go in a bucket); a spawn egg only. */
    public static final net.minecraft.world.item.Item KINGFISHER_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"kingfisher_spawn_egg")))
                    .spawns(KINGFISHER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void kingfisher() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"kingfisher"),KINGFISHER);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"kingfisher_spawn_egg"),KINGFISHER_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(KINGFISHER_SPAWN_EGG));
        // Put down by the stock at a river or lake bank by day; an egg, a command or a hatch may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(KINGFISHER,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,Kingfisher::checkSpawnRules);
        SmallFaunaStock.bind("kingfisher",KINGFISHER);
    }
    static void kingfisherAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(KINGFISHER,Kingfisher.createAttributes());
    }

    // SLOT hummingbird (SF2-16)
    /** 2.1: a hitbox of .2 by .2 (4 texels of body, .3 chicken). MISC, as every stocked type (ABUNDANCE): the stock puts it down, never
     *  vanilla's spawner. Names are spelled out in full so this hunk adds no import line. The id is also the nest program's chick type
     *  ({@code BirdEggs.Species.HUMMINGBIRD.entity()}), so registering it turns the generated woven hollow clutches of the warm wood
     *  into the hummingbird's own. */
    public static final net.minecraft.world.entity.EntityType<Hummingbird> HUMMINGBIRD=net.minecraft.world.entity.EntityType.Builder
            .of(Hummingbird::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.2F,.2F).eyeHeight(.15F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"hummingbird")));
    /** 2.0.5: no raw item, no bucket; a spawn egg only. */
    public static final net.minecraft.world.item.Item HUMMINGBIRD_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"hummingbird_spawn_egg")))
                    .spawns(HUMMINGBIRD).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void hummingbird() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"hummingbird"),HUMMINGBIRD);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"hummingbird_spawn_egg"),HUMMINGBIRD_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(HUMMINGBIRD_SPAWN_EGG));
        // Put down by the stock at a bloom flower by hollow-bearing wood in the day; an egg or a command may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(HUMMINGBIRD,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,Hummingbird::checkSpawnRules);
        SmallFaunaStock.bind("hummingbird",HUMMINGBIRD);
    }
    static void hummingbirdAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(HUMMINGBIRD,Hummingbird.createAttributes());
    }

    // SLOT canyon_wren (SF2-17)
    /** 2.1: a hitbox of .25 by .25 (5 texels of body and a 2-texel bill). MISC, as every stocked type (ABUNDANCE): the stock puts it down,
     *  never vanilla's spawner. Names are spelled out in full so this hunk adds no import line. The id is also the nest program's chick type
     *  ({@code BirdEggs.Species.CANYON_WREN.entity()}), so registering it turns the generated ledge clutches of the canyons into the wren's own. */
    public static final net.minecraft.world.entity.EntityType<CanyonWren> CANYON_WREN=net.minecraft.world.entity.EntityType.Builder
            .of(CanyonWren::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.25F,.25F).eyeHeight(.2F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"canyon_wren")));
    /** 2.0.5: no raw item, no bucket (a bird does not go in a bucket); a spawn egg only. */
    public static final net.minecraft.world.item.Item CANYON_WREN_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"canyon_wren_spawn_egg")))
                    .spawns(CANYON_WREN).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void canyonWren() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"canyon_wren"),CANYON_WREN);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"canyon_wren_spawn_egg"),CANYON_WREN_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(CANYON_WREN_SPAWN_EGG));
        // Put down by the stock on a canyon wall by day; an egg, a command or a hatch may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(CANYON_WREN,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,CanyonWren::checkSpawnRules);
        SmallFaunaStock.bind("canyon_wren",CANYON_WREN);
    }
    static void canyonWrenAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(CANYON_WREN,CanyonWren.createAttributes());
    }

    // SLOT burrowing_owl (SF2-18)
    /** 2.1: a hitbox of .35 by .55 (7 texels of body on 4-texel legs, .8 chicken). MISC, as every stocked type (ABUNDANCE): the stock puts it
     *  down, never vanilla's spawner. Names are spelled out in full so this hunk adds no import line. The id is also the nest program's chick
     *  type ({@code BirdEggs.Species.BURROWING_OWL.entity()}), so registering it turns a laid owl clutch into owls. */
    public static final net.minecraft.world.entity.EntityType<BurrowingOwl> BURROWING_OWL=net.minecraft.world.entity.EntityType.Builder
            .of(BurrowingOwl::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.35F,.55F).eyeHeight(.45F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"burrowing_owl")));
    /** 2.0.5: no raw item, no bucket (a bird does not go in a bucket); a spawn egg only. */
    public static final net.minecraft.world.item.Item BURROWING_OWL_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"burrowing_owl_spawn_egg")))
                    .spawns(BURROWING_OWL).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void burrowingOwl() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"burrowing_owl"),BURROWING_OWL);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"burrowing_owl_spawn_egg"),BURROWING_OWL_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(BURROWING_OWL_SPAWN_EGG));
        // Put down by the stock on open ground in a colony's country by day and dusk; an egg, a command or a hatch may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(BURROWING_OWL,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,BurrowingOwl::checkSpawnRules);
        SmallFaunaStock.bind("burrowing_owl",BURROWING_OWL);
    }
    static void burrowingOwlAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(BURROWING_OWL,BurrowingOwl.createAttributes());
    }

    // SLOT ptarmigan (SF2-19)
    static void ptarmigan() {PerchersContent.registerPtarmigan();}
    static void ptarmiganAttributes() {PerchersContent.ptarmiganAttributes();}

    // SLOT swiftlet_flock (SF2-20): the type is the species' own entity id (cave_swiftlet), so the egg clock and NestGen's cups find it
    static void swiftletFlock() {SwiftletContent.register();}
    static void swiftletFlockAttributes() {SwiftletContent.registerAttributes();}

    // SLOT bunting_flock (SF2-21): the type is the species' own entity id (snow_bunting), so the egg clock and the ice worm's eats tag find it
    static void buntingFlock() {BuntingContent.register();}
    static void buntingFlockAttributes() {BuntingContent.registerAttributes();}

    // SLOT krill_swarm (SF2-22): the type, egg and registration live in KrillContent (this class must load without a bootstrapped game)
    static void krillSwarm() {KrillContent.register();}
    static void krillSwarmAttributes() {KrillContent.registerAttributes();}

    // SLOT brine_shrimp_swarm (SF2-23): the type, egg, bucket and registration live in BrineShrimpContent (this class must load without a bootstrapped game)
    static void brineShrimpSwarm() {BrineShrimpContent.register();}
    static void brineShrimpSwarmAttributes() {BrineShrimpContent.registerAttributes();}

    // SLOT ice_worm (SF2-24): the type, egg and registration live in IceWormContent (this class must load without a bootstrapped game)
    static void iceWorm() {IceWormContent.register();}
    static void iceWormAttributes() {IceWormContent.registerAttributes();}

    // SLOT mole_crab (SF2-25): the type, egg, bait item and registration live in MoleCrabContent (this class must load without a bootstrapped game)
    static void moleCrab() {MoleCrabContent.register();}
    static void moleCrabAttributes() {MoleCrabContent.registerAttributes();}

    // SLOT starfish (SF2-26): the type, egg and registration live in StarfishContent (this class must load without a bootstrapped game)
    static void starfish() {StarfishContent.register();}
    static void starfishAttributes() {StarfishContent.registerAttributes();}

    // SLOT seahorse (SF2-27): the type, egg, bucket and registration live in SeahorseContent (this class must load without a bootstrapped game)
    static void seahorse() {SeahorseContent.register();}
    static void seahorseAttributes() {SeahorseContent.registerAttributes();}

    // SLOT sea_slug (SF2-28)
    static void seaSlug() {SeaSlugContent.register();}
    static void seaSlugAttributes() {}

    // SLOT octopus (SF2-29)
    static void octopus() {OctopusContent.register();}
    static void octopusAttributes() {OctopusContent.registerAttributes();}

    // SLOT yeti_crab_cluster (SF2-30): the type, egg and registration live in YetiCrabContent (this class must load without a bootstrapped game)
    static void yetiCrabCluster() {YetiCrabContent.register();}
    static void yetiCrabClusterAttributes() {YetiCrabContent.registerAttributes();}

    // SLOT comb_jelly (SF2-31): the type, egg and registration live in CombJellyContent (this class must load without a bootstrapped game)
    static void combJelly() {CombJellyContent.register();}
    static void combJellyAttributes() {CombJellyContent.registerAttributes();}

    // SLOT flamingo (SF2-32)
    /** 2.1: a hitbox of .6 by 1.5 (8 texels of body, 10 of neck and 14 of leg, a chicken's height and a half). MISC, as every stocked type
     *  (ABUNDANCE): the stock puts it down, never vanilla's spawner. Names are spelled out in full so this hunk adds no import line. The id is
     *  also the nest program's chick type ({@code BirdEggs.Species.FLAMINGO.entity()}), so registering it turns a laid or generated mound
     *  clutch into flamingos. */
    public static final net.minecraft.world.entity.EntityType<Flamingo> FLAMINGO=net.minecraft.world.entity.EntityType.Builder
            .of(Flamingo::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.6F,1.5F).eyeHeight(1.35F).clientTrackingRange(10)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"flamingo")));
    /** 2.0.5: no raw item, no bucket (a bird does not go in a bucket); a spawn egg only. */
    public static final net.minecraft.world.item.Item FLAMINGO_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"flamingo_spawn_egg")))
                    .spawns(FLAMINGO).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void flamingo() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"flamingo"),FLAMINGO);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"flamingo_spawn_egg"),FLAMINGO_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(FLAMINGO_SPAWN_EGG));
        // Put down by the stock in the shallows of a brine lake by day; an egg, a command or a hatch may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(FLAMINGO,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,Flamingo::checkSpawnRules);
        SmallFaunaStock.bind("flamingo",FLAMINGO);
    }
    static void flamingoAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(FLAMINGO,Flamingo.createAttributes());
    }

    // SLOT pupfish (SF2-33): the type, egg, bucket and registration live in PupfishContent (this class must load without a bootstrapped game)
    static void pupfish() {PupfishContent.register();}
    static void pupfishAttributes() {PupfishContent.registerAttributes();}

    // SLOT fennec (SF2-34): the type, egg and registration live in FennecContent (this class must load without a bootstrapped game)
    static void fennec() {FennecContent.register();}
    static void fennecAttributes() {FennecContent.registerAttributes();}

    // SLOT sidewinder (SF2-35)
    /** 2.1: a hitbox of .4 by .15 (22 texels long, 1.7 cod). MISC, as every stocked type (ABUNDANCE): the stock puts it down, never
     *  vanilla's spawner. Names are spelled out in full so this hunk adds no import line. */
    public static final net.minecraft.world.entity.EntityType<Sidewinder> SIDEWINDER=net.minecraft.world.entity.EntityType.Builder
            .of(Sidewinder::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.4F,.15F).eyeHeight(.1F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"sidewinder")));
    /** 2.0.5: no raw item, no bucket (a snake in a bucket does not make sense here); a spawn egg only. */
    public static final net.minecraft.world.item.Item SIDEWINDER_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"sidewinder_spawn_egg")))
                    .spawns(SIDEWINDER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void sidewinder() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"sidewinder"),SIDEWINDER);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"sidewinder_spawn_egg"),SIDEWINDER_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(SIDEWINDER_SPAWN_EGG));
        // Put down by the stock on dune sand at dusk and night; an egg or a command may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(SIDEWINDER,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,Sidewinder::checkSpawnRules);
        // The poison cooldown map is static: drop it with the world so a younger world's clock never meets an old stamp.
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s->Sidewinder.forgetPoisoned());
        SmallFaunaStock.bind("sidewinder",SIDEWINDER);
    }
    static void sidewinderAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(SIDEWINDER,Sidewinder.createAttributes());
    }

    // SLOT dart_frog (SF2-36)
    /** 2.1: a hitbox of .25 by .22 (the picked look B r2: 5 units long, 4.2 wide and 3.5 tall; SF2-60). MISC, as every stocked type (ABUNDANCE): the stock puts it down, never
     *  vanilla's spawner. Names are spelled out in full so this hunk adds no import line. */
    public static final net.minecraft.world.entity.EntityType<DartFrog> DART_FROG=net.minecraft.world.entity.EntityType.Builder
            .of(DartFrog::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.25F,.22F).eyeHeight(.1F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"dart_frog")));
    /** 2.0.5: no raw item, no bucket (a frog in a bucket does not make sense here); a spawn egg only. */
    public static final net.minecraft.world.item.Item DART_FROG_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"dart_frog_spawn_egg")))
                    .spawns(DART_FROG).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void dartFrog() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"dart_frog"),DART_FROG);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"dart_frog_spawn_egg"),DART_FROG_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(DART_FROG_SPAWN_EGG));
        // Put down by the stock on a rainforest floor; an egg or a command may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(DART_FROG,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,DartFrog::checkSpawnRules);
        SmallFaunaStock.bind("dart_frog",DART_FROG);
    }
    static void dartFrogAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(DART_FROG,DartFrog.createAttributes());
    }

    // SLOT pebble_toad (SF2-37)
    /** 2.1: a hitbox of .2 by .19 (4 texels, .3 cod). MISC, as every stocked type (ABUNDANCE): the stock puts it down, never
     *  vanilla's spawner. Names are spelled out in full so this hunk adds no import line. */
    public static final net.minecraft.world.entity.EntityType<PebbleToad> PEBBLE_TOAD=net.minecraft.world.entity.EntityType.Builder
            .of(PebbleToad::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.2F,.19F).eyeHeight(.12F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"pebble_toad")));
    /** 2.0.5: no raw item, no bucket; a spawn egg only. */
    public static final net.minecraft.world.item.Item PEBBLE_TOAD_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"pebble_toad_spawn_egg")))
                    .spawns(PEBBLE_TOAD).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void pebbleToad() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"pebble_toad"),PEBBLE_TOAD);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"pebble_toad_spawn_egg"),PEBBLE_TOAD_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(PEBBLE_TOAD_SPAWN_EGG));
        // Put down by the stock on the summit rock; an egg or a command may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(PEBBLE_TOAD,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,PebbleToad::checkSpawnRules);
        SmallFaunaStock.bind("pebble_toad",PEBBLE_TOAD);
    }
    static void pebbleToadAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(PEBBLE_TOAD,PebbleToad.createAttributes());
    }

    // SLOT dwarf_chameleon (SF2-38)
    /** 2.1: a hitbox of .3 by .4 (the picked look A is 6.4 texels tall with its casque; the design's .25 was the stand-in's). MISC, as every stocked type (ABUNDANCE): the stock puts it down,
     *  never vanilla's spawner. Names are spelled out in full so this hunk adds no import line. */
    public static final net.minecraft.world.entity.EntityType<DwarfChameleon> DWARF_CHAMELEON=net.minecraft.world.entity.EntityType.Builder
            .of(DwarfChameleon::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.3F,.4F).eyeHeight(.3F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"dwarf_chameleon")));
    /** 2.0.5: no raw item, no bucket; a spawn egg only. */
    public static final net.minecraft.world.item.Item DWARF_CHAMELEON_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"dwarf_chameleon_spawn_egg")))
                    .spawns(DWARF_CHAMELEON).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void dwarfChameleon() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"dwarf_chameleon"),DWARF_CHAMELEON);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"dwarf_chameleon_spawn_egg"),DWARF_CHAMELEON_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(DWARF_CHAMELEON_SPAWN_EGG));
        // Put down by the stock in the fynbos; an egg or a command may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(DWARF_CHAMELEON,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,DwarfChameleon::checkSpawnRules);
        SmallFaunaStock.bind("dwarf_chameleon",DWARF_CHAMELEON);
    }
    static void dwarfChameleonAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(DWARF_CHAMELEON,DwarfChameleon.createAttributes());
    }

    // SLOT snow_monkey (SF2-39)
    /** 2.1: a hitbox of .6 by .8 (a juvenile .6 of it). MISC, as every stocked type (ABUNDANCE): the stock puts it down, never
     *  vanilla's spawner. Names are spelled out in full so this hunk adds no import line. */
    public static final net.minecraft.world.entity.EntityType<SnowMonkey> SNOW_MONKEY=net.minecraft.world.entity.EntityType.Builder
            .of(SnowMonkey::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.6F,.8F).eyeHeight(.65F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"snow_monkey")));
    /** 2.0.5: no raw item, no bucket; a spawn egg only. */
    public static final net.minecraft.world.item.Item SNOW_MONKEY_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"snow_monkey_spawn_egg")))
                    .spawns(SNOW_MONKEY).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void snowMonkey() {
        var ns=org.realisticworldgen.fabric.RealisticWorldgen.ID;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"snow_monkey"),SNOW_MONKEY);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(ns,"snow_monkey_spawn_egg"),SNOW_MONKEY_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(SNOW_MONKEY_SPAWN_EGG));
        // Put down by the stock in a spring basin; an egg or a command may put it anywhere.
        net.minecraft.world.entity.SpawnPlacements.register(SNOW_MONKEY,net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,SnowMonkey::checkSpawnRules);
        SmallFaunaStock.bind("snow_monkey",SNOW_MONKEY);
    }
    static void snowMonkeyAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(SNOW_MONKEY,SnowMonkey.createAttributes());
    }

}
