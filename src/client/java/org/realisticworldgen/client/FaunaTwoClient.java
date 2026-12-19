package org.realisticworldgen.client;

/** SMALL FAUNA 2 (SF2-1a). The client half of programs 2 and 3's slots: one empty renderer method per animal, called from
 *  {@link SmallFaunaClient#register()}. An animal's card fills ONLY its own method with one line,
 *  {@code FaunaTempRenderer.register(id, TYPE)} (swarms: {@code FaunaSwarmRenderer.register(TYPE)}); an install card (GATE: LOOK)
 *  later replaces that line with the picked look. Each slot opens with a {@code // SLOT <id> (SF2-<n>)} comment and is separated by a
 *  blank line, so every card's change is its own hunk. */
public final class FaunaTwoClient {
    private FaunaTwoClient() {}

    /** Called once from {@link SmallFaunaClient#register()}. */
    public static void register() {
        robin();
        hedgehog();
        mole();
        pocketGopher();
        gardenSnail();
        pondSnail();
        garterSnake();
        kingfisher();
        hummingbird();
        canyonWren();
        dipper();
        burrowingOwl();
        HuntingOwlRenderer.register();
        MaleoRenderer.register();
        ptarmigan();
        swiftletFlock();
        buntingFlock();
        BirdFlockRenderer.registerButterflies(org.realisticworldgen.fabric.fauna.ButterflyContent.PUDDLING_BUTTERFLIES);
        BirdFlockRenderer.registerDove(org.realisticworldgen.fabric.fauna.RockDoveContent.ROCK_DOVE);
        BirdFlockRenderer.registerMacaw(org.realisticworldgen.fabric.fauna.MacawContent.MACAW);
        CaveColonyRenderer.register();
        krillSwarm();
        brineShrimpSwarm();
        iceWorm();
        moleCrab();
        starfish();
        FlatSpriteRenderer.register(org.realisticworldgen.fabric.fauna.AntContent.TRAIL,FlatSpriteRenderer.HARVESTER);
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

    // SLOT robin (SF2-10)
    // the installed look B on the woodpecker's model (SF2-50)
    static void robin() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(RobinRenderer.LAYER,RobinModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.RobinContent.ROBIN,RobinRenderer::new);
    }

    // SLOT hedgehog (SF2-11)
    // the installed look A (SF2-50)
    static void hedgehog() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(HedgehogRenderer.LAYER,HedgehogModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.FaunaTwoContent.HEDGEHOG,HedgehogRenderer::new);
    }

    // PF-D2c: the pocket gopher (the picked look A)
    static void pocketGopher() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(PocketGopherRenderer.LAYER,PocketGopherModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.GopherContent.POCKET_GOPHER,PocketGopherRenderer::new);
    }

    // SLOT mole (SF2-12)
    // the installed look B (SF2-50)
    static void mole() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(MoleRenderer.LAYER,MoleModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.MoleContent.MOLE,MoleRenderer::new);
    }

    // SLOT garden_snail (SF2-13)
    static void gardenSnail() {SnailRenderer.register(org.realisticworldgen.fabric.fauna.SnailContent.GARDEN_SNAIL);}

    // SLOT pond_snail (SF2-13)
    static void pondSnail() {SnailRenderer.register(org.realisticworldgen.fabric.fauna.SnailContent.POND_SNAIL);}

    // SLOT garter_snake (SF2-14)
    // the installed look B (SF2-51)
    static void garterSnake() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(GarterSnakeRenderer.LAYER,GarterSnakeModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.FaunaTwoContent.GARTER_SNAKE,GarterSnakeRenderer::new);
    }

    // SLOT kingfisher (SF2-15): the installed look B, built on the woodpecker (SF2-52)
    static void kingfisher() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(KingfisherRenderer.LAYER,KingfisherModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.KINGFISHER,KingfisherRenderer::new);
    }

    // SLOT hummingbird (SF2-16): the installed look A, built on the woodpecker and shrunk toward the design size (SF2-52)
    static void hummingbird() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(HummingbirdRenderer.LAYER,HummingbirdModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.HUMMINGBIRD,HummingbirdRenderer::new);
    }

    // SLOT dipper (PF-W1I): the installed look A, exactly, on the woodpecker's part names
    static void dipper() {DipperRenderer.register();}

    // SLOT canyon_wren (SF2-17): the installed look A, exactly, on the woodpecker's part names (SF2-52)
    static void canyonWren() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(CanyonWrenRenderer.LAYER,CanyonWrenModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.CANYON_WREN,CanyonWrenRenderer::new);
    }

    // SLOT burrowing_owl (SF2-18)
    // the installed look B on the woodpecker's bird body (SF2-53)
    static void burrowingOwl() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(BurrowingOwlRenderer.LAYER,BurrowingOwlModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.BURROWING_OWL,BurrowingOwlRenderer::new);
    }

    // SLOT ptarmigan (SF2-19)
    // the installed look B on the woodpecker's bird body (SF2-53)
    static void ptarmigan() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(PtarmiganRenderer.LAYER,PtarmiganModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.PerchersContent.PTARMIGAN,PtarmiganRenderer::new);
    }

    // SLOT swiftlet_flock (SF2-20): the installed look B on the woodpecker's part names, forty members in one model (SF2-54)
    static void swiftletFlock() {BirdFlockRenderer.registerSwiftlet(org.realisticworldgen.fabric.fauna.SwiftletContent.CAVE_SWIFTLET);}

    // SLOT bunting_flock (SF2-21): the installed look A, four parts a bird, a winter and a breeding skin by the plumage byte (SF2-54)
    static void buntingFlock() {BirdFlockRenderer.registerBunting(org.realisticworldgen.fabric.fauna.BuntingContent.SNOW_BUNTING);}

    // SLOT krill_swarm (SF2-22): the picked look B in a model of 48 krill (installed by SF2-55)
    static void krillSwarm() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(KrillSwarmModel.LAYER,KrillSwarmModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.KrillContent.KRILL_SWARM,KrillSwarmRenderer::new);
    }

    // SLOT brine_shrimp_swarm (SF2-23)
    // Installed by SF2-55: the picked look B (round 2) in a model of 16 shrimp, belly up
    static void brineShrimpSwarm() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(BrineShrimpSwarmModel.LAYER,BrineShrimpSwarmModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.BrineShrimpContent.BRINE_SHRIMP_SWARM,BrineShrimpSwarmRenderer::new);
    }

    // SLOT ice_worm (SF2-24): the one flat sprite renderer with the picked look A strip
    static void iceWorm() {
        FlatSpriteRenderer.register(org.realisticworldgen.fabric.fauna.IceWormContent.ICE_WORM,FlatSpriteRenderer.ICE_WORM);
    }

    // SLOT mole_crab (SF2-25): the picked look B strips (art/mole_crab; installed by SF2-55)
    static void moleCrab() {
        FlatSpriteRenderer.register(org.realisticworldgen.fabric.fauna.MoleCrabContent.MOLE_CRAB,MOLE_CRAB_STRIP);
    }
    /** 2.19: BURIED is the default texture and OUT the alternate (the synched {@code alt}); 4 frames each, 5 ticks a frame, ping-pong
     *  (the antennae sweep, the legs dig), no leaving frames (a crab is simply gone), a .4 block quad (the size table; the picked look B
     *  was laid for it: the crab with its leg tips is 13 of the frame's 16 texels, a third of a block), lit by the world. */
    static final FlatSpriteRenderer.Strip MOLE_CRAB_STRIP=new FlatSpriteRenderer.Strip(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"textures/entity/mole_crab/mole_crab.png"),
            net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,"textures/entity/mole_crab/mole_crab_out.png"),
            4,4,true,0,5,.4F,true,true);

    // SLOT starfish (SF2-26): the one flat sprite renderer with the four picked look B strips
    static void starfish() {
        FlatSpriteRenderer.register(org.realisticworldgen.fabric.fauna.StarfishContent.STARFISH,FlatSpriteRenderer.STARFISH);
    }

    // SLOT seahorse (SF2-27): the picked look D, installed (SF2-56)
    static void seahorse() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(SeahorseRenderer.LAYER,SeahorseModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.SeahorseContent.SEAHORSE,SeahorseRenderer::new);
    }

    // SLOT sea_slug (SF2-28): the picked look B, installed (SF2-56): SeaSlugRenderer.register adds the model layer too
    static void seaSlug() {SeaSlugRenderer.register(org.realisticworldgen.fabric.fauna.SeaSlugContent.SEA_SLUG);}

    // SLOT octopus (SF2-29)
    static void octopus() {OctopusRenderer.register(org.realisticworldgen.fabric.fauna.OctopusContent.OCTOPUS);}

    // SLOT yeti_crab_cluster (SF2-30): the installed render (the picked look C, up to five crabs on one model, clinging to the wall)
    static void yetiCrabCluster() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(YetiCrabClusterModel.LAYER,YetiCrabClusterModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.YetiCrabContent.YETI_CRAB_CLUSTER,YetiCrabClusterRenderer::new);
    }

    // SLOT comb_jelly (SF2-31): installed in program 3, look A's body with look B's lobes and tentacle planes
    static void combJelly() {CombJellyRenderer.register(org.realisticworldgen.fabric.fauna.CombJellyContent.COMB_JELLY);}

    // SLOT flamingo (SF2-32)
    // the installed look D on the woodpecker's bird body (SF2-58)
    static void flamingo() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(FlamingoRenderer.LAYER,FlamingoModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.FLAMINGO,FlamingoRenderer::new);
    }

    // SLOT pupfish (SF2-33): installed by the program-3 install run, the picked look B, seven parts, two skins
    static void pupfish() {PupfishRenderer.register(org.realisticworldgen.fabric.fauna.PupfishContent.PUPFISH);}

    // SLOT fennec (SF2-34)
    static void fennec() {FennecRenderer.register();}

    // SLOT sidewinder (SF2-35)
    static void sidewinder() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(SidewinderRenderer.LAYER,SidewinderModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.SIDEWINDER,SidewinderRenderer::new);
    }

    // SLOT dart_frog (SF2-36)
    static void dartFrog() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(DartFrogRenderer.LAYER,DartFrogModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.DART_FROG,DartFrogRenderer::new);
    }

    // SLOT pebble_toad (SF2-37)
    static void pebbleToad() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(PebbleToadRenderer.LAYER,PebbleToadModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.PEBBLE_TOAD,PebbleToadRenderer::new);
    }

    // SLOT dwarf_chameleon (SF2-38)
    static void dwarfChameleon() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(DwarfChameleonRenderer.LAYER,DwarfChameleonModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.DWARF_CHAMELEON,DwarfChameleonRenderer::new);
    }

    // SLOT snow_monkey (SF2-39)
    static void snowMonkey() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(SnowMonkeyRenderer.LAYER,SnowMonkeyModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.SNOW_MONKEY,SnowMonkeyRenderer::new);
    }

}
