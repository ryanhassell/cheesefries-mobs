package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.realisticworldgen.fabric.RealisticWorldgen;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** MORE FAUNA MF-G0f. The client half of the twenty MORE-FAUNA animals, called once from {@link PlanetClient} beside
 *  {@link BigFaunaClient}. It is empty on purpose: an animal reaches the client only with its install card (MF-I&lt;n&gt;), which adds
 *  ONE line to {@link #slots}, {@code sink.renderer("<id>", <Animal>Renderer::new);}, in a block opened by a
 *  {@code // SLOT MF-I<n>} comment and separated by a blank line (model layers go through {@code sink.layer}). Until then the animal
 *  has no renderer and is not in {@code MoreFaunaContent.LIVE}.
 *
 *  The lines are written once, against a {@link Sink}: the real one ({@link #register()}) registers the renderer for the entity
 *  type of that id, and a recording one ({@link #renderedIds()}) only notes the id, which is how {@link #RENDERED} is known
 *  without a client and how {@code MoreFaunaCoverageTests} asks whether every live id has a renderer. */
public final class MoreFaunaClient {
    private MoreFaunaClient() {}

    /** Where a slot line sends a renderer: the registry, or a recorder. */
    public abstract static class Sink {
        /** The renderer of the entity type registered under this id (a path of the mod's namespace). */
        public abstract <T extends Entity> void renderer(String id,EntityRendererProvider<T> provider);
        /** A model layer: {@code sink.layer(() -> ModelLayerRegistry.registerModelLayer(Renderer.LAYER, Model::createBodyLayer))}.
         *  Run by the real sink only. */
        public abstract void layer(Runnable registration);
    }

    /** The ids that have a renderer: one per {@code renderer} line of {@link #slots}. EMPTY at MF-G0. */
    public static final Set<String> RENDERED=renderedIds();

    /** Called once from {@link PlanetClient}. */
    public static void register() {
        slots(new Sink() {
            @Override public <T extends Entity> void renderer(String id,EntityRendererProvider<T> provider) {
                var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,id)).orElse(null);
                if(type==null) throw new IllegalStateException("MORE FAUNA renderer for an entity type that is not registered: "+id);
                @SuppressWarnings("unchecked") EntityType<? extends T> typed=(EntityType<? extends T>)type;
                EntityRenderers.register(ENTITY_RENDERER,typed,new EntityRendererProvider<T>() {
                    @Override public net.minecraft.client.renderer.entity.EntityRenderer<T,?> create(EntityRendererProvider.Context context) {
                        return provider.create(context);
                    }
                });
            }
            @Override public void layer(Runnable registration) {registration.run();}
        });
    }

    /** The ids {@link #slots} gives a renderer, found without a client (a recorder runs the same lines). */
    public static Set<String> renderedIds() {
        var ids=new LinkedHashSet<String>();
        slots(new Sink() {
            @Override public <T extends Entity> void renderer(String id,EntityRendererProvider<T> provider) {ids.add(id);}
            @Override public void layer(Runnable registration) {}
        });
        return Collections.unmodifiableSet(ids);
    }

    /** Which live ids have no renderer: the ids of {@code live} that {@code rendered} lacks. Pure. */
    public static Set<String> missing(Set<String> live,Set<String> rendered) {
        var out=new LinkedHashSet<String>();
        for(var id:live) if(!rendered.contains(id)) out.add(id);
        return Collections.unmodifiableSet(out);
    }

    /** One block per installed animal, appended by its install card (MF-I&lt;n&gt;). */
    private static void slots(Sink sink) {
        // SLOT lines are appended here, one per install card.

        // SLOT MF-I3
        sink.layer(() -> net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(BadgerRenderer.LAYER,BadgerModel::createBodyLayer));
        sink.layer(() -> net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(BadgerRenderer.CUB_LAYER,BadgerModel::createCubLayer));
        sink.renderer("badger",BadgerRenderer::new);
        // SLOT MF-I4
        sink.renderer("raccoon",RaccoonRenderer::new);
        sink.layer(() -> net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(RaccoonRenderer.LAYER,RaccoonModel::createBodyLayer));
        sink.layer(() -> net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(RaccoonRenderer.KIT_LAYER,RaccoonModel::createKitLayer));
        // SLOT MF-I1
        sink.renderer("red_deer",RedDeerRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(RedDeerRenderer.LAYER,RedDeerModel::createBodyLayer));
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(RedDeerRenderer.CALF_LAYER,RedDeerModel::createCalfLayer));
        // SLOT MF-I17
        sink.renderer("sturgeon",SturgeonRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(SturgeonRenderer.LAYER,SturgeonModel::createBodyLayer));

        // SLOT MF-I11
        sink.renderer("beluga",BelugaRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(BelugaRenderer.LAYER,BelugaModel::createBodyLayer));
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(BelugaRenderer.CALF_LAYER,BelugaModel::createCalfLayer));
        // SLOT MF-I14
        sink.renderer("hagfish",HagfishRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(HagfishRenderer.LAYER,HagfishModel::createBodyLayer));

        // SLOT MF-I18
        sink.renderer("pike",PikeRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(PikeRenderer.LAYER,PikeModel::createBodyLayer));
        // SLOT MF-I19
        sink.renderer("freshwater_mussel",FreshwaterMusselRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(FreshwaterMusselRenderer.LAYER,FreshwaterMusselModel::createBodyLayer));
        // SLOT MF-I2
        sink.layer(WildBoarRenderer::layers);
        sink.renderer("wild_boar",WildBoarRenderer::new);

        // SLOT MF-I7
        sink.layer(() -> net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(
                DesertTortoiseRenderer.LAYER,DesertTortoiseModel::createAdultLayer));
        sink.layer(() -> net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(
                DesertTortoiseRenderer.YOUNG_LAYER,DesertTortoiseModel::createYoungLayer));
        sink.renderer("desert_tortoise",DesertTortoiseRenderer::new);
        // SLOT MF-I5
        sink.layer(LynxRenderer::registerLayers);
        sink.renderer("lynx",LynxRenderer::new);
        // SLOT MF-I6
        sink.layer(SnowshoeHareRenderer::registerLayers);
        sink.renderer("snowshoe_hare",SnowshoeHareRenderer::new);
        // SLOT MF-I8
        sink.layer(() -> ModelLayerRegistry.registerModelLayer(MeerkatRenderer.LAYER, MeerkatModel::createBodyLayer));
        sink.layer(() -> ModelLayerRegistry.registerModelLayer(MeerkatRenderer.PUP_LAYER, MeerkatModel::createPupLayer));
        sink.renderer("meerkat", MeerkatRenderer::new);
        // SLOT MF-I9
        sink.layer(RockHyraxRenderer::registerLayers);
        sink.renderer("rock_hyrax",RockHyraxRenderer::new);
        // SLOT MF-I10
        sink.layer(VicunaRenderer::layers);
        sink.renderer("vicuna",VicunaRenderer::new);

        // SLOT MF-I12
        sink.renderer("whale_shark",WhaleSharkRenderer::new);
        sink.layer(WhaleSharkRenderer::registerLayers);
        sink.renderer("red_kangaroo",KangarooRenderer::new);
        sink.renderer("bighorn_sheep",BighornRenderer::new);
        sink.layer(KangarooRenderer::registerLayers);
        sink.layer(BighornRenderer::registerLayers);
        sink.renderer("yak",YakRenderer::new);
        sink.layer(YakRenderer::registerLayers);
        sink.renderer("okapi",OkapiRenderer::new);
        sink.layer(OkapiRenderer::registerLayers);
        sink.renderer("tiger",TigerRenderer::new);
        sink.layer(TigerRenderer::registerLayers);
        sink.renderer("komodo_dragon",KomodoRenderer::new);
        sink.layer(KomodoRenderer::registerLayers);
        sink.renderer("anaconda",AnacondaRenderer::new);
        sink.layer(AnacondaRenderer::registerLayers);
        sink.renderer("tapir",TapirRenderer::new);
        sink.layer(TapirRenderer::registerLayers);
        sink.renderer("capybara",CapybaraRenderer::new);
        sink.layer(CapybaraRenderer::registerLayers);
        sink.renderer("wandering_albatross",AlbatrossRenderer::new);
        sink.layer(AlbatrossRenderer::registerLayers);
        sink.renderer("sailfish",SailfishRenderer::new);
        sink.layer(SailfishRenderer::registerLayers);
        sink.renderer("bobbit_worm",BobbitWormRenderer::new);
        sink.layer(BobbitWormRenderer::registerLayers);
        sink.renderer("decorator_crab",DecoratorCrabRenderer::new);
        sink.layer(DecoratorCrabRenderer::registerLayers);
        sink.renderer("peacock_mantis_shrimp",MantisShrimpRenderer::new);
        sink.layer(MantisShrimpRenderer::registerLayers);
        sink.renderer("midnight_parrotfish",ParrotfishRenderer::new);
        sink.renderer("marine_hatchetfish",HatchetfishRenderer::new);
        sink.layer(ParrotfishRenderer::registerLayers);
        sink.layer(HatchetfishRenderer::registerLayers);
        sink.renderer("ocean_sunfish",SunfishRenderer::new);
        sink.layer(SunfishRenderer::registerLayers);
        sink.renderer("oarfish",OarfishRenderer::new);
        sink.layer(OarfishRenderer::registerLayers);
        sink.renderer("lesser_egyptian_jerboa",JerboaRenderer::new);
        sink.layer(JerboaRenderer::registerLayers);
        sink.renderer("greater_roadrunner",RoadrunnerRenderer::new);
        sink.layer(RoadrunnerRenderer::registerLayers);
        sink.renderer("thorny_devil",ThornyDevilRenderer::new);
        sink.layer(ThornyDevilRenderer::registerLayers);
        sink.renderer("texas_horned_lizard",HornedLizardRenderer::new);
        sink.layer(HornedLizardRenderer::registerLayers);
        sink.renderer("star_nosed_mole",StarMoleRenderer::new);
        sink.layer(StarMoleRenderer::registerLayers);
        sink.renderer("atlantic_puffin",PuffinRenderer::new);
        sink.layer(PuffinRenderer::registerLayers);
        sink.renderer("mountain_goat",MountainGoatRenderer::new);
        sink.layer(MountainGoatRenderer::registerLayers);
        sink.renderer("american_pika",PikaRenderer::new);
        sink.layer(PikaRenderer::registerLayers);
        sink.renderer("bearded_vulture",VultureRenderer::new);
        sink.layer(VultureRenderer::registerLayers);
        sink.renderer("african_jacana",JacanaRenderer::new);
        sink.layer(JacanaRenderer::registerLayers);
        sink.renderer("glass_frog",GlassFrogRenderer::new);
        sink.layer(GlassFrogRenderer::registerLayers);
        sink.renderer("fishing_cat",FishingCatRenderer::new);
        sink.layer(FishingCatRenderer::registerLayers);
        sink.renderer("red_crowned_crane",CraneRenderer::new);
        sink.layer(CraneRenderer::registerLayers);
        sink.renderer("australian_lungfish",LungfishRenderer::new);
        sink.layer(LungfishRenderer::registerLayers);
        sink.renderer("alligator_snapping_turtle",SnapperRenderer::new);
        sink.layer(SnapperRenderer::registerLayers);
        sink.renderer("american_white_pelican",PelicanRenderer::new);
        sink.layer(PelicanRenderer::registerLayers);
        sink.renderer("gharial",GharialRenderer::new);
        sink.layer(GharialRenderer::registerLayers);
        sink.renderer("common_basilisk",BasiliskRenderer::new);
        sink.layer(BasiliskRenderer::registerLayers);
        sink.renderer("shoebill",ShoebillRenderer::new);
        sink.layer(ShoebillRenderer::registerLayers);
        sink.renderer("leafcutter_ant",LeafcutterRenderer::new);
        sink.layer(LeafcutterRenderer::registerLayers);
        sink.renderer("jaguar",JaguarRenderer::new);
        sink.layer(JaguarRenderer::registerLayers);
        sink.renderer("rhinoceros_hornbill",HornbillRenderer::new);
        sink.layer(HornbillRenderer::registerLayers);
        sink.renderer("kakapo",KakapoRenderer::new);
        sink.layer(KakapoRenderer::registerLayers);
        sink.renderer("southern_cassowary",CassowaryRenderer::new);
        sink.layer(CassowaryRenderer::registerLayers);
        sink.renderer("spectacled_flying_fox",FlyingFoxRenderer::new);
        sink.layer(FlyingFoxRenderer::registerLayers);
        sink.renderer("malayan_colugo",ColugoRenderer::new);
        sink.layer(ColugoRenderer::registerLayers);
        sink.renderer("three_toed_sloth",SlothRenderer::new);
        sink.layer(SlothRenderer::registerLayers);
        sink.renderer("superb_lyrebird",LyrebirdRenderer::new);
        sink.layer(LyrebirdRenderer::registerLayers);
        sink.renderer("satin_bowerbird",BowerbirdRenderer::new);
        sink.layer(BowerbirdRenderer::registerLayers);
        sink.renderer("grass_mouse",GrassMouseRenderer::new);
        sink.layer(GrassMouseRenderer::registerLayers);
        sink.renderer("maned_wolf",ManedWolfRenderer::new);
        sink.layer(ManedWolfRenderer::registerLayers);
        sink.renderer("african_wild_dog",WildDogRenderer::new);
        sink.layer(WildDogRenderer::registerLayers);
        sink.renderer("crested_porcupine",PorcupineRenderer::new);
        sink.layer(PorcupineRenderer::registerLayers);
        sink.renderer("aardvark",AardvarkRenderer::new);
        sink.layer(AardvarkRenderer::registerLayers);
        sink.renderer("spotted_hyena",HyenaRenderer::new);
        sink.layer(HyenaRenderer::registerLayers);
        sink.renderer("secretarybird",SecretarybirdRenderer::new);
        sink.layer(SecretarybirdRenderer::registerLayers);
        sink.renderer("gemsbok",GemsbokRenderer::new);
        sink.layer(GemsbokRenderer::registerLayers);
        sink.renderer("gerenuk",GerenukRenderer::new);
        sink.layer(GerenukRenderer::registerLayers);
        sink.renderer("springbok",SpringbokRenderer::new);
        sink.layer(SpringbokRenderer::registerLayers);
        sink.renderer("plains_zebra",PlainsZebraRenderer::new);
        sink.layer(PlainsZebraRenderer::registerLayers);
        sink.renderer("spider_monkey",SpiderMonkeyRenderer::new);
        sink.layer(SpiderMonkeyRenderer::registerLayers);
        sink.renderer("chimpanzee",ChimpanzeeRenderer::new);
        sink.layer(ChimpanzeeRenderer::registerLayers);
        sink.renderer("gorilla",GorillaRenderer::new);
        sink.layer(GorillaRenderer::registerLayers);
        sink.renderer("ring_tailed_lemur",RingTailedLemurRenderer::new);
        sink.layer(RingTailedLemurRenderer::registerLayers);
        sink.renderer("opossum",OpossumRenderer::new);
        sink.layer(OpossumRenderer::registerLayers);
        sink.renderer("wolverine",WolverineRenderer::new);
        sink.layer(WolverineRenderer::registerLayers);
        sink.renderer("stoat",StoatRenderer::new);
        sink.layer(StoatRenderer::registerLayers);
        sink.renderer("frostling",FrostlingRenderer::new);
        sink.layer(FrostlingRenderer::registerLayers);
        sink.renderer("red_panda",RedPandaRenderer::new);
        sink.layer(RedPandaRenderer::registerLayers);
        sink.renderer("dragonfly",DragonflyRenderer::new);
        sink.layer(DragonflyRenderer::registerLayers);
        sink.renderer("spotted_garden_eel",GardenEelRenderer::new);
        sink.layer(GardenEelRenderer::registerLayers);
        sink.renderer("manta_ray",MantaRayRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(MantaRayRenderer.LAYER,MantaRayModel::createBodyLayer));
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(MantaRayRenderer.PUP_LAYER,MantaRayModel::createPupLayer));

        // SLOT MF-I13
        sink.renderer("reef_shark",ReefSharkRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(ReefSharkRenderer.LAYER,ReefSharkModel::createBodyLayer));
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(ReefSharkRenderer.PUP_LAYER,ReefSharkModel::createPupLayer));

        // SLOT MF-I15
        sink.renderer("anglerfish",AnglerfishRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(AnglerfishRenderer.LAYER,AnglerfishModel::createBodyLayer));

        // SLOT MF-I20
        sink.renderer("manatee",ManateeRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(ManateeRenderer.LAYER,ManateeModel::createBodyLayer));
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(ManateeRenderer.CALF_LAYER,ManateeModel::createCalfLayer));
        // SLOT MF-I16
        sink.renderer("cuttlefish",CuttlefishRenderer::new);
        sink.layer(()->net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(CuttlefishRenderer.LAYER,CuttlefishModel::createBodyLayer));

    }
}
