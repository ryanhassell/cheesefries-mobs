package org.realisticworldgen.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import org.realisticworldgen.fabric.JellyfishContent;

/** Keeps optional entity models and their ambient effects out of the base client. */
public final class CheesefriesMobsClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        MorphTextures.install();
        WildlifeDiscoveries.install();
        WildlifeAtlas.install();
        NaturalistScreen.register();
        FaunaPortraits.register();
        org.realisticworldgen.fabric.fauna.FaunaMinecraftia.open = book -> {
            var client = net.minecraft.client.Minecraft.getInstance();
            if (client.player != null && client.gui.screen() == null) client.gui.setScreen(new FaunaMinecraftiaScreen(book));
        };
        ModelLayerRegistry.registerModelLayer(UpsideDownJellyfishRenderer.LAYER,UpsideDownJellyfishModel::createBodyLayer);
        // R318, R321. The two animals of the termite mound savanna.
        ModelLayerRegistry.registerModelLayer(PangolinRenderer.LAYER,PangolinModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.SavannaLife.PANGOLIN,PangolinRenderer::new);

        ModelLayerRegistry.registerModelLayer(TermiteRenderer.LAYER,TermiteModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(TermiteRenderer.YOUNG_LAYER,TermiteModel::createYoungLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.SavannaLife.TERMITE,TermiteRenderer::new);

        ModelLayerRegistry.registerModelLayer(GiantAnteaterRenderer.LAYER,GiantAnteaterModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(GiantAnteaterRenderer.PUP_LAYER,GiantAnteaterModel::createPupLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.SavannaLife.GIANT_ANTEATER,GiantAnteaterRenderer::new);
        ModelLayerRegistry.registerModelLayer(DungBeetleRenderer.LAYER,DungBeetleModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.SavannaLife.DUNG_BEETLE,DungBeetleRenderer::new);
        ModelLayerRegistry.registerModelLayer(CrabRenderer.LAYER,CrabModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,JellyfishContent.UPSIDE_DOWN_JELLYFISH,UpsideDownJellyfishRenderer::new);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.ShoreLife.CRAB,CrabRenderer::new);
        // CRAYFISH 2.5 (CF-8). The picked look, in the skin of each colour variant.
        ModelLayerRegistry.registerModelLayer(CrayfishRenderer.LAYER,CrayfishModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.CrayfishContent.CRAYFISH,CrayfishRenderer::new);
        // VOLCANIC UNDERWORLD VU-F1. The blind squat lobster.
        ModelLayerRegistry.registerModelLayer(SquatLobsterRenderer.LAYER,SquatLobsterModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.fauna.SquatLobsterContent.SQUAT_LOBSTER,SquatLobsterRenderer::new);
        // SMALL FAUNA. The temporary looks of the program animals (each card fills its own slot).
        SmallFaunaClient.register();
        BigFaunaClient.register();
        MoreFaunaClient.register();
        // VU-F2. The cave woodrat's model layer and renderer.
        CaveWoodratRenderer.register();
        CaveCricketRenderer.register();
        OuterFaunaRenderer.register();
        SledClient.register();
        // SMALL FAUNA SF-3. The one renderer for every flat sprite (the lizard's tail; the earthworm joins in SF-17).
        FlatSpriteRenderer.registerAll();
        // R316. The hermit crab of the same strand, which wears the shells R296's otters leave on it.
        ModelLayerRegistry.registerModelLayer(HermitCrabRenderer.LAYER,HermitCrabModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.ShoreLife.HERMIT_CRAB,HermitCrabRenderer::new);
        // R336, R337. The eggs in a nest take their colour from the bird that laid them, and the odd one in a clutch
        // takes its own, which is how a brood parasite's egg is nearly -- and not quite -- the rest.
        BirdNestTints.register();
        // R314. The heron of the shallow fresh margins.
        ModelLayerRegistry.registerModelLayer(HeronRenderer.LAYER,HeronModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.HeronContent.HERON,HeronRenderer::new);
        // R391. The duck of the prairie potholes, which tips up.
        ModelLayerRegistry.registerModelLayer(DuckRenderer.LAYER,DuckModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.DuckContent.DUCK,DuckRenderer::new);
        // R362, pkg/penguin2. The two penguins and their chicks: the Adelie of the cold rocky shores, with the stolen
        // pebble in its bill, and the emperor of the winter sea ice, with its egg on its feet.
        for(var design:PenguinModel.Design.values())
            ModelLayerRegistry.registerModelLayer(PenguinRenderer.layer(design),()->PenguinModel.createBodyLayer(design));
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.PenguinContent.ADELIE_PENGUIN,PenguinRenderer::adelie);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.PenguinContent.EMPEROR_PENGUIN,PenguinRenderer::emperor);
        // R298, R300. The herds of the cold north: the musk ox that rings, and the reindeer that walks a route.
        // R363, R364. The two animals of the frozen sea.
        ModelLayerRegistry.registerModelLayer(WalrusRenderer.LAYER,WalrusModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.PackIceLife.WALRUS,WalrusRenderer::new);
        ModelLayerRegistry.registerModelLayer(NarwhalRenderer.LAYER,NarwhalModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.PackIceLife.NARWHAL,NarwhalRenderer::new);
        // R319, R333. The great whale of the open ocean and the orca pod of its cold end. The whale is the one
        // animal in the mod drawn at TRUE SIZE with no renderer scale at all, so that a texel on it is a texel on a
        // block (R334).
        ModelLayerRegistry.registerModelLayer(WhaleRenderer.LAYER,WhaleModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.GreatWhales.WHALE,WhaleRenderer::new);
        ModelLayerRegistry.registerModelLayer(OrcaRenderer.LAYER,OrcaModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.GreatWhales.ORCA,OrcaRenderer::new);
        // R331. The ibex of the crags.
        ModelLayerRegistry.registerModelLayer(IbexRenderer.LAYER,IbexModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.CragLife.IBEX,IbexRenderer::new);
        ModelLayerRegistry.registerModelLayer(MuskOxRenderer.LAYER,MuskOxModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(MuskOxRenderer.CALF_LAYER,MuskOxModel::createCalfLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.HerdContent.MUSK_OX,MuskOxRenderer::new);
        ModelLayerRegistry.registerModelLayer(ReindeerRenderer.LAYER,ReindeerModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(ReindeerRenderer.CALF_LAYER,ReindeerModel::createCalfLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.HerdContent.REINDEER,ReindeerRenderer::new);
        // R304. The brown bear, and its cub, which is the same layer at half the scale -- a cub has to read as a cub
        // from far enough away that a player gives the pair room.
        ModelLayerRegistry.registerModelLayer(PlatypusRenderer.LAYER, PlatypusModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.PlatypusContent.PLATYPUS, PlatypusRenderer::new);
        ModelLayerRegistry.registerModelLayer(LurkerRenderer.LAYER, LurkerModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.mercury.MercuryContent.LURKER, LurkerRenderer::new);
        ModelLayerRegistry.registerModelLayer(BrownBearRenderer.BLACK,()->BrownBearModel.createBodyLayer(true));
        ModelLayerRegistry.registerModelLayer(BrownBearRenderer.BLACK_CUB,()->BrownBearModel.createCubLayer(true));
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.BrownBearContent.BLACK_BEAR,ctx->new BrownBearRenderer(ctx,true));
        ModelLayerRegistry.registerModelLayer(BrownBearRenderer.LAYER,BrownBearModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(BrownBearRenderer.CUB_LAYER,BrownBearModel::createCubLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.BrownBearContent.BROWN_BEAR,BrownBearRenderer::new);
        // VOLCANIC-UNDERWORLD VU-M1, VU-M2. The Smoldered (a zombie) and the Embered (a skeleton) on vanilla's own meshes,
        // with the left arm and left leg on sheet areas of their own (VU-M3).
        ModelLayerRegistry.registerModelLayer(org.realisticworldgen.client.volcanic.VolcanicModelLayers.SMOLDERED,
                org.realisticworldgen.client.volcanic.VolcanicModelLayers::smolderedLayer);
        ModelLayerRegistry.registerModelLayer(org.realisticworldgen.client.volcanic.VolcanicModelLayers.EMBERED,
                org.realisticworldgen.client.volcanic.VolcanicModelLayers::emberedLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.volcanic.VolcanicUndeadContent.SMOLDERED,
                org.realisticworldgen.client.volcanic.SmolderedRenderer::new);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.volcanic.VolcanicUndeadContent.EMBERED,
                org.realisticworldgen.client.volcanic.EmberedRenderer::new);
        // R348 and R296. The two animals of the open sea and the kelp forest.
        ModelLayerRegistry.registerModelLayer(FlyingFishRenderer.LAYER,FlyingFishModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.OpenOceanContent.FLYING_FISH,FlyingFishRenderer::new);
        ModelLayerRegistry.registerModelLayer(SeaOtterRenderer.LAYER,SeaOtterModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(SeaOtterRenderer.PUP_LAYER,SeaOtterModel::createPupLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.SeaOtterMob.SEA_OTTER,SeaOtterRenderer::new);
        // R291, R292, R293. The three animals of the dark water: the two in the caves and the one on the deep floor.
        ModelLayerRegistry.registerModelLayer(BlindCaveFishRenderer.LAYER,BlindCaveFishModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.CaveWaterLife.BLIND_CAVE_FISH,BlindCaveFishRenderer::new);
        ModelLayerRegistry.registerModelLayer(CaveOlmRenderer.LAYER,CaveOlmModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.CaveWaterLife.CAVE_OLM,CaveOlmRenderer::new);
        ModelLayerRegistry.registerModelLayer(GiantIsopodRenderer.LAYER,GiantIsopodModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.DeepFloorLife.GIANT_ISOPOD,GiantIsopodRenderer::new);
        // R301, R365. The two animals of a wooded stream: the one that changes the valley and the one that slides
        // into it.
        ModelLayerRegistry.registerModelLayer(BeaverRenderer.LAYER,BeaverModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.StreamLife.BEAVER,BeaverRenderer::new);
        ModelLayerRegistry.registerModelLayer(RiverOtterRenderer.PUP,RiverOtterPupModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(RiverOtterRenderer.LAYER,RiverOtterModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.StreamLife.RIVER_OTTER,RiverOtterRenderer::new);
        // R303, R306, R307. The living wood: the woodpecker that cuts the hollows and the squirrel that lives in them.
        ModelLayerRegistry.registerModelLayer(WoodpeckerRenderer.LAYER,WoodpeckerModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.WoodlandLife.WOODPECKER,WoodpeckerRenderer::new);
        // R311. A wild wolf carrying a piece of meat it picked up has it drawn in its jaws (vanilla's fox draws its
        // own; the bear's is its renderer's).
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.EVENT.register((type,renderer,helper,context)->{
            if(renderer instanceof net.minecraft.client.renderer.entity.WolfRenderer wolf)
                helper.register(new HeldMeat.Layer<>(wolf,
                        model->new net.minecraft.client.model.geom.ModelPart[]{model.root().getChild("head"),model.root().getChild("head").getChild("real_head")},
                        HeldMeat.WOLF));
        });
        ModelLayerRegistry.registerModelLayer(SquirrelRenderer.LAYER,SquirrelModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.WoodlandLife.SQUIRREL,SquirrelRenderer::new);
        // R401. The sugar glider of the warm wooded country.
        ModelLayerRegistry.registerModelLayer(SugarGliderRenderer.LAYER,SugarGliderModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.GliderContent.SUGAR_GLIDER,SugarGliderRenderer::new);
        AirEffect[] effects={new OtterThrows(),new BearThrows(),new MuskOxThrows(),new WhaleThrows(),new OrcaThrows(),
                new BeaverThrows(),new RiverOtterThrows(),new HeronThrows(),new BaitballChurn(),new AnimalVoices()};
        Air.install(effects);
        // R349. Where the balls are, twice a second; remembered for a second and a half after the server last said so.
        ClientPlayNetworking.registerGlobalReceiver(org.realisticworldgen.fabric.BaitballPackets.Ball.TYPE,(packet,context)->{
            var level=context.client().level;
            if(level!=null) BaitballChurn.receive(packet,level.getGameTime());
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register(
                (client,level)->forgetEffects(effects));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->forgetEffects(effects));
    }

    private static void forgetEffects(AirEffect[] effects) {
        for(var effect:effects)if(effect instanceof AnimalThrows animals)animals.forget();
        BaitballChurn.forget();
    }
}
