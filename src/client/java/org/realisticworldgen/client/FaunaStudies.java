package org.realisticworldgen.client;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.volcanic.VolcanicModelLayers;
import org.realisticworldgen.fabric.fauna.OuterFaunaContent;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** A still pose of each animal's own model. No spawned entities, level lookup, random roll,
 * goal selection or live animal state. The same root is reused while turning the page's model. */
final class FaunaStudies {
    private FaunaStudies() {}
    record Body(Identifier texture) {}
    private static final Map<String,Body> BODIES = bodies();

    private static Map<String,Body> bodies() {
        Map<String,Body> entries = new HashMap<>();
        var file = FaunaStudies.class.getResourceAsStream("/assets/realistic_worldgen/fauna_studies.tsv");
        try (var lines = new BufferedReader(new InputStreamReader(Objects.requireNonNull(file), StandardCharsets.UTF_8))) {
            for (String line; (line = lines.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                var row = line.split("\t");
                var body = new Body(Identifier.parse(row[1]));
                if (entries.putIfAbsent(row[0],body) != null) throw new IllegalStateException(row[0]);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Map.copyOf(entries);
    }

    static Body body(String species, String form) {
        if (species.equals("tiger") && form.equals("field_a")) form = "jungle";
        if (species.equals("starfish") && form.equals("shiny")) form = "ochre_purple";
        return BODIES.getOrDefault(species+"."+form, BODIES.get(species));
    }

    static boolean flat(String species) {
        return switch (species) {
            case "earthworm", "harvester_ant", "ice_worm", "mole_crab", "starfish" -> true;
            default -> false;
        };
    }

    private static <T> ModelPart pose(Model<T> model, T state) {
        if (state instanceof EntityRenderState frame) frame.ageInTicks = 8f;
        model.setupAnim(state);
        return model.root();
    }

    private static <T> ModelPart pose(Model<T> model, T state, Consumer<T> prepare) {
        prepare.accept(state);
        return pose(model, state);
    }

    // A single representative fills the frame, even for flock and swarm renderers.
    private static ModelPart flock(ModelPart root) {
        root.getChild("m0").yRot = 0;
        return root;
    }

    private static ModelPart single(KrillSwarmModel model, KrillSwarmRenderState state) {
        state.count = 1;
        state.isInWater = true;
        pose(model,state);
        model.poseOne(state);
        return model.root();
    }

    private static ModelPart single(BrineShrimpSwarmModel model, BrineShrimpSwarmRenderState state) {
        state.count = 1;
        state.isInWater = true;
        pose(model,state);
        model.poseOne(state);
        return model.root();
    }

    private static ModelPart single(ShrimpSwarmModel model, ShrimpSwarmRenderState state) {
        state.count = 1;
        state.isInWater = true;
        pose(model,state);
        model.poseOne(new ShrimpSwarmLayout.Placed(0,0,0,0,0,0,1,.28f,false),8f);
        return model.root();
    }

    private static ModelPart single(ButterflyModel model, FlockRenderState state) {
        state.count = 1;
        var root = pose(model,state);
        var insect = root.getChild("m0");
        for (int i=0; i<64 && !insect.getChild("spread").visible; i++) {
            state.ageInTicks = i;
            model.setupAnim(state);
        }
        return flock(root);
    }

    private static ModelPart penguin(PenguinModel.Design design) {
        var layer = PenguinModel.createBodyLayer(design);
        return pose(new PenguinModel(layer.bakeRoot(),design), new PenguinRenderState());
    }

    private static ModelPart outer(OuterFaunaContent.Species species) {
        var rig = OuterFaunaRenderer.Rig.load(species);
        return pose(new OuterFaunaRenderer.Model(rig.bake().bakeRoot(),rig), new OuterFaunaRenderer.State());
    }

    private static ModelPart smoldered() {
        var root = VolcanicModelLayers.flipBottomFaces(VolcanicModelLayers.smolderedLayer().bakeRoot());
        root.getChild("left_arm").xRot = root.getChild("right_arm").xRot = -1.48f;
        return root;
    }

    private static ModelPart sprite(int frames, int height) {
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("strip",CubeListBuilder.create().texOffs(0,0)
                .addBox(-8,-height/2f,0,16,height,0, Set.of(Direction.NORTH)),net.minecraft.client.model.geom.PartPose.ZERO);
        return LayerDefinition.create(mesh,16,height*frames).bakeRoot();
    }

    static ModelPart build(String species, String form) {
        return switch (species) {
            case "aardvark" -> pose(new AardvarkRenderer.Model(AardvarkRenderer.Model.layer().bakeRoot()), new AardvarkRenderer.State());
            case "adelie_penguin" -> penguin(PenguinModel.Design.ADELIE);
            case "african_jacana" -> pose(new JacanaRenderer.Model(JacanaRenderer.Model.layer().bakeRoot()), new JacanaRenderer.State(),
                    s -> s.grounded = true);
            case "african_wild_dog" -> pose(new WildDogRenderer.Model(WildDogRenderer.Model.layer().bakeRoot()), new WildDogRenderer.State());
            case "alligator_snapping_turtle" -> pose(new SnapperRenderer.Model(SnapperRenderer.Model.layer().bakeRoot()), new SnapperRenderer.State(),
                    s -> s.grounded = true);
            case "american_pika" -> pose(new PikaRenderer.Model(PikaRenderer.Model.layer().bakeRoot()), new PikaRenderer.State(),
                    s -> s.grounded = true);
            case "american_white_pelican" -> pose(new PelicanRenderer.Model(PelicanRenderer.Model.layer().bakeRoot()), new PelicanRenderer.State(),
                    s -> s.grounded = true);
            case "anaconda" -> pose(new AnacondaRenderer.Model(AnacondaRenderer.Model.layer().bakeRoot()), new AnacondaRenderer.State(),
                    s -> s.grounded = true);
            case "andean_condor" -> pose(new CondorModel(CondorModel.createBodyLayer().bakeRoot()), new CondorRenderState());
            case "anglerfish" -> pose(new AnglerfishModel(AnglerfishModel.createBodyLayer().bakeRoot()), new AnglerfishRenderState(),
                    s -> { s.inWater = true; s.isInWater = true; });
            case "archerfish" -> pose(new ArcherfishModel(ArcherfishModel.createBodyLayer().bakeRoot()), new ArcherfishRenderState(),
                    s -> s.isInWater = true);
            case "astral_bell" -> outer(OuterFaunaContent.Species.ASTRAL_BELL);
            case "atlantic_puffin" -> pose(new PuffinRenderer.Model(PuffinRenderer.Model.layer().bakeRoot()), new PuffinRenderer.State(),
                    s -> { s.count = 1; s.grounded = true; });
            case "australian_lungfish" -> pose(new LungfishRenderer.Model(LungfishRenderer.Model.layer().bakeRoot()), new LungfishRenderer.State(),
                    s -> s.isInWater = true);
            case "badger" -> pose(new BadgerModel(BadgerModel.createBodyLayer().bakeRoot()), new BadgerRenderState());
            case "barn_owl" -> pose(new HuntingOwlModel(HuntingOwlModel.barn().bakeRoot(), false), new HuntingOwlModel.State());
            case "basalt_sentinel" -> outer(OuterFaunaContent.Species.BASALT_SENTINEL);
            case "bat_colony" -> pose(new net.minecraft.client.model.ambient.BatModel(net.minecraft.client.model.ambient.BatModel.createBodyLayer().bakeRoot()), new net.minecraft.client.renderer.entity.state.BatRenderState());
            case "bearded_vulture" -> pose(new VultureRenderer.Model(VultureRenderer.Model.layer().bakeRoot()), new VultureRenderer.State(),
                    s -> s.grounded = true);
            case "beaver" -> pose(new BeaverModel(BeaverModel.createBodyLayer().bakeRoot()), new BeaverRenderState(),
                    s -> s.isInWater = true);
            case "beluga" -> pose(new BelugaModel(BelugaModel.createBodyLayer().bakeRoot()), new BelugaRenderState(),
                    s -> s.isInWater = true);
            case "bighorn_sheep" -> pose(new BighornRenderer.Model(BighornRenderer.Model.layer().bakeRoot()), new BighornRenderer.State());
            case "bison" -> pose(new BisonModel(BisonModel.createBodyLayer().bakeRoot(), false), new BisonRenderState());
            case "black_bear" -> pose(new BrownBearModel(BrownBearModel.createBodyLayer(true).bakeRoot(), false), new BrownBearRenderState(),
                    s -> s.black = true);
            case "blind_cave_fish" -> pose(new BlindCaveFishModel(BlindCaveFishModel.createBodyLayer().bakeRoot()), new BlindCaveFishRenderState(),
                    s -> s.isInWater = true);
            case "bluegill" -> pose(new BluegillModel(BluegillModel.createBodyLayer().bakeRoot()), new BluegillRenderState(),
                    s -> { s.isInWater = true; s.male = true; });
            case "bobbit_worm" -> pose(new BobbitWormRenderer.Model(BobbitWormRenderer.Model.layer().bakeRoot()), new BobbitWormRenderer.State(),
                    s -> s.isInWater = true);
            case "brine_shrimp_swarm" -> single(new BrineShrimpSwarmModel(BrineShrimpSwarmModel.createBodyLayer().bakeRoot()), new BrineShrimpSwarmRenderState());
            case "brook_trout" -> pose(new BrookTroutModel(BrookTroutModel.createBodyLayer().bakeRoot()), new BrookTroutRenderState(),
                    s -> s.isInWater = true);
            case "brown_bear" -> pose(new BrownBearModel(BrownBearModel.createBodyLayer().bakeRoot(), false), new BrownBearRenderState());
            case "burrowing_owl" -> pose(new BurrowingOwlModel(BurrowingOwlModel.createBodyLayer().bakeRoot()), new BurrowingOwlRenderState());
            case "canary" -> pose(new CanaryModel(CanaryModel.createBodyLayer().bakeRoot(), false), new CanaryRenderState());
            case "canyon_wren" -> pose(new CanyonWrenModel(CanyonWrenModel.createBodyLayer().bakeRoot()), new CanyonWrenRenderState());
            case "capybara" -> pose(new CapybaraRenderer.Model(CapybaraRenderer.Model.layer().bakeRoot()), new CapybaraRenderer.State(),
                    s -> s.isInWater = true);
            case "catfish" -> pose(new CatfishModel(CatfishModel.createBodyLayer().bakeRoot()), new CatfishRenderState(),
                    s -> s.isInWater = true);
            case "cave_cricket" -> pose(new CaveCricketRenderer.Model(CaveCricketRenderer.Model.layer().bakeRoot()), new CaveCricketRenderer.State());
            case "cave_olm" -> pose(new CaveOlmModel(CaveOlmModel.createBodyLayer().bakeRoot()), new CaveOlmRenderState());
            case "cave_swiftlet" -> flock(pose(new SwiftletFlockModel(SwiftletFlockModel.createBodyLayer().bakeRoot()), new FlockRenderState(),
                    s -> s.count = 1));
            case "cave_woodrat" -> pose(new CaveWoodratModel(CaveWoodratModel.createBodyLayer().bakeRoot()), new CaveWoodratRenderState());
            case "chimpanzee" -> pose(new ChimpanzeeRenderer.Model(ChimpanzeeRenderer.Model.layer().bakeRoot()), new ChimpanzeeRenderer.State());
            case "chorus_oracle" -> outer(OuterFaunaContent.Species.CHORUS_ORACLE);
            case "comb_jelly" -> pose(new CombJellyModel(CombJellyModel.createBodyLayer().bakeRoot()), new CombJellyRenderState(),
                    s -> { s.inWater = true; s.isInWater = true; });
            case "common_basilisk" -> pose(new BasiliskRenderer.Model(BasiliskRenderer.Model.layer().bakeRoot()), new BasiliskRenderer.State(),
                    s -> s.grounded = true);
            case "crab" -> pose(new CrabModel(CrabModel.createBodyLayer().bakeRoot()), new CrabRenderState(),
                    s -> s.isInWater = true);
            case "crayfish" -> pose(new CrayfishModel(CrayfishModel.createBodyLayer().bakeRoot()), new CrayfishRenderState(),
                    s -> { s.inWater = true; s.isInWater = true; });
            case "crested_porcupine" -> pose(new PorcupineRenderer.Model(PorcupineRenderer.Model.layer().bakeRoot()), new PorcupineRenderer.State());
            case "crocodile" -> pose(new CrocodileModel(CrocodileModel.createBodyLayer().bakeRoot()), new CrocodileRenderState());
            case "cuttlefish" -> pose(new CuttlefishModel(CuttlefishModel.createBodyLayer().bakeRoot()), new CuttlefishRenderState(),
                    s -> s.isInWater = true);
            case "dart_frog" -> pose(new DartFrogModel(DartFrogModel.createBodyLayer().bakeRoot()), new DartFrogRenderState());
            case "decorator_crab" -> pose(new DecoratorCrabRenderer.Model(DecoratorCrabRenderer.Model.layer().bakeRoot()), new DecoratorCrabRenderer.State(),
                    s -> s.isInWater = true);
            case "desert_tortoise" -> pose(new DesertTortoiseModel(DesertTortoiseModel.createAdultLayer().bakeRoot(), false), new DesertTortoiseRenderState(),
                    s -> s.male = true);
            case "dipper" -> pose(new DipperModel(DipperModel.createBodyLayer().bakeRoot(), false), new DipperRenderState());
            case "dragonfly" -> pose(new DragonflyRenderer.Model(DragonflyRenderer.Model.layer().bakeRoot()), new DragonflyRenderer.State());
            case "duck" -> pose(new DuckModel(DuckModel.createBodyLayer().bakeRoot()), new DuckRenderState());
            case "dung_beetle" -> pose(new DungBeetleModel(DungBeetleModel.createBodyLayer().bakeRoot()), new DungBeetleRenderState());
            case "dwarf_chameleon" -> pose(new DwarfChameleonModel(DwarfChameleonModel.createBodyLayer().bakeRoot()), new DwarfChameleonRenderState());
            case "earthworm" -> sprite(8, 16);
            case "eel" -> pose(new EelModel(EelModel.createBodyLayer().bakeRoot()), new EelRenderState(),
                    s -> s.isInWater = true);
            case "elephant" -> pose(new ElephantModel(ElephantModel.createBodyLayer().bakeRoot()), new ElephantRenderState());
            case "embered" -> VolcanicModelLayers.emberedLayer().bakeRoot();
            case "emperor_penguin" -> penguin(PenguinModel.Design.EMPEROR);
            case "fennec" -> pose(new FennecModel(FennecModel.createBodyLayer().bakeRoot()), new FennecRenderState());
            case "fishing_cat" -> pose(new FishingCatRenderer.Model(FishingCatRenderer.Model.layer().bakeRoot()), new FishingCatRenderer.State(),
                    s -> s.grounded = true);
            case "flamingo" -> pose(new FlamingoModel(FlamingoModel.createBodyLayer().bakeRoot()), new FlamingoRenderState());
            case "flounder" -> pose(new FlounderModel(FlounderModel.createBodyLayer().bakeRoot()), new FlounderRenderState(),
                    s -> { s.inWater = true; s.isInWater = true; });
            case "flying_fish" -> pose(new FlyingFishModel(FlyingFishModel.createBodyLayer().bakeRoot()), new FlyingFishRenderState(),
                    s -> s.isInWater = true);
            case "freshwater_mussel" -> pose(new FreshwaterMusselModel(FreshwaterMusselModel.createBodyLayer().bakeRoot()), new FreshwaterMusselRenderState());
            case "frostling" -> pose(new FrostlingRenderer.Model(FrostlingRenderer.Model.layer().bakeRoot()), new FrostlingRenderer.State());
            case "furnace_maw" -> outer(OuterFaunaContent.Species.FURNACE_MAW);
            case "garden_snail" -> pose(new SnailModel(SnailModel.createBodyLayer().bakeRoot()), new SnailRenderState());
            case "garter_snake" -> pose(new GarterSnakeModel(GarterSnakeModel.createBodyLayer().bakeRoot()), new GarterSnakeRenderState());
            case "gemsbok" -> pose(new GemsbokRenderer.Model(GemsbokRenderer.Model.layer().bakeRoot()), new GemsbokRenderer.State());
            case "geode_mimic" -> outer(OuterFaunaContent.Species.GEODE_MIMIC);
            case "gerenuk" -> pose(new GerenukRenderer.Model(GerenukRenderer.Model.layer().bakeRoot()), new GerenukRenderer.State());
            case "gharial" -> pose(new GharialRenderer.Model(GharialRenderer.Model.layer().bakeRoot()), new GharialRenderer.State(),
                    s -> s.grounded = true);
            case "giant_anteater" -> pose(new GiantAnteaterModel(GiantAnteaterModel.createBodyLayer().bakeRoot()), new GiantAnteaterRenderState());
            case "giant_isopod" -> pose(new GiantIsopodModel(GiantIsopodModel.createBodyLayer().bakeRoot()), new GiantIsopodRenderState(),
                    s -> s.isInWater = true);
            case "giraffe" -> pose(new GiraffeModel(GiraffeModel.createBodyLayer().bakeRoot(), false), new GiraffeRenderState());
            case "glass_frog" -> pose(new GlassFrogRenderer.Model(GlassFrogRenderer.Model.layer().bakeRoot()), new GlassFrogRenderer.State(),
                    s -> s.grounded = true);
            case "gorilla" -> pose(new GorillaRenderer.Model(GorillaRenderer.Model.layer().bakeRoot(), false), new GorillaRenderer.State());
            case "grass_mouse" -> pose(new GrassMouseRenderer.Model(GrassMouseRenderer.Model.layer().bakeRoot()), new GrassMouseRenderer.State());
            case "greater_roadrunner" -> pose(new RoadrunnerRenderer.Model(RoadrunnerRenderer.Model.layer().bakeRoot()), new RoadrunnerRenderer.State(),
                    s -> s.grounded = true);
            case "grey_seal" -> pose(new GreySealModel(GreySealModel.createBodyLayer().bakeRoot()), new GreySealRenderState(),
                    s -> s.isInWater = true);
            case "hagfish" -> pose(new HagfishModel(HagfishModel.createBodyLayer().bakeRoot()), new HagfishRenderState(),
                    s -> s.isInWater = true);
            case "harvester_ant" -> sprite(1, 32);
            case "hedgehog" -> pose(new HedgehogModel(HedgehogModel.createBodyLayer().bakeRoot()), new HedgehogRenderState());
            case "hermit_crab" -> pose(new HermitCrabModel(HermitCrabModel.createBodyLayer().bakeRoot()), new HermitCrabRenderState(),
                    s -> s.isInWater = true);
            case "heron" -> pose(new HeronModel(HeronModel.createBodyLayer().bakeRoot()), new HeronRenderState());
            case "herring" -> pose(new HerringModel(HerringModel.createBodyLayer().bakeRoot()), new HerringRenderState(),
                    s -> { s.inWater = true; s.isInWater = true; });
            case "hippo" -> pose(new HippoModel(HippoModel.createBodyLayer().bakeRoot()), new HippoRenderState(),
                    s -> s.isInWater = true);
            case "hummingbird" -> pose(new HummingbirdModel(HummingbirdModel.createBodyLayer().bakeRoot()), new HummingbirdRenderState(),
                    s -> s.male = true);
            case "ibex" -> pose(new IbexModel(IbexModel.createBodyLayer().bakeRoot()), new IbexRenderState(),
                    s -> s.male = true);
            case "ice_worm" -> sprite(8, 16);
            case "jaguar" -> pose(new JaguarRenderer.Model(JaguarRenderer.Model.layer().bakeRoot()), new JaguarRenderer.State(),
                    s -> s.grounded = true);
            case "kakapo" -> pose(new KakapoRenderer.Model(KakapoRenderer.Model.layer().bakeRoot()), new KakapoRenderer.State());
            case "kingfisher" -> pose(new KingfisherModel(KingfisherModel.createBodyLayer().bakeRoot()), new KingfisherRenderState(),
                    s -> s.male = true);
            case "komodo_dragon" -> pose(new KomodoRenderer.Model(KomodoRenderer.Model.layer().bakeRoot()), new KomodoRenderer.State(),
                    s -> s.grounded = true);
            case "krill_swarm" -> single(new KrillSwarmModel(KrillSwarmModel.createBodyLayer().bakeRoot()), new KrillSwarmRenderState());
            case "lava_lizard" -> pose(new LavaLizardModel(LavaLizardModel.createBodyLayer().bakeRoot()), new LavaLizardRenderState(),
                    s -> s.male = true);
            case "leafcutter_ant" -> pose(new LeafcutterRenderer.Model(LeafcutterRenderer.Model.layer().bakeRoot()), new LeafcutterRenderer.State());
            case "lesser_egyptian_jerboa" -> pose(new JerboaRenderer.Model(JerboaRenderer.Model.layer().bakeRoot()), new JerboaRenderer.State(),
                    s -> s.grounded = true);
            case "lion" -> pose(new LionModel(LionModel.male().bakeRoot(), false), new LionRenderState(),
                    s -> s.male = true);
            case "lizard" -> pose(new LizardModel(LizardModel.createBodyLayer().bakeRoot()), new LizardRenderState());
            case "lynx" -> pose(new LynxModel(LynxModel.createBodyLayer().bakeRoot()), new LynxRenderState());
            case "macaw" -> flock(pose(new MacawModel(MacawModel.createBodyLayer().bakeRoot()), new FlockRenderState(),
                    s -> s.count = 1));
            case "malayan_colugo" -> pose(new ColugoRenderer.Model(ColugoRenderer.Model.layer().bakeRoot()), new ColugoRenderer.State());
            case "maleo" -> pose(new MaleoRenderer.Model(MaleoRenderer.Model.layer().bakeRoot()), new MaleoRenderer.State());
            case "manatee" -> pose(new ManateeModel(ManateeModel.createBodyLayer().bakeRoot()), new ManateeRenderState(),
                    s -> s.isInWater = true);
            case "maned_wolf" -> pose(new ManedWolfRenderer.Model(ManedWolfRenderer.Model.layer().bakeRoot()), new ManedWolfRenderer.State());
            case "manta_ray" -> pose(new MantaRayModel(MantaRayModel.createBodyLayer().bakeRoot()), new MantaRayRenderState(),
                    s -> s.isInWater = true);
            case "marine_hatchetfish" -> pose(new HatchetfishRenderer.Model(HatchetfishRenderer.Model.layer().bakeRoot()), new HatchetfishRenderer.State(),
                    s -> s.isInWater = true);
            case "marine_iguana" -> pose(new MarineIguanaModel(MarineIguanaModel.createBodyLayer().bakeRoot()), new MarineIguanaRenderState());
            case "marmot" -> pose(new MarmotModel(MarmotModel.createBodyLayer().bakeRoot(), false), new MarmotRenderState());
            case "meerkat" -> pose(new MeerkatModel(MeerkatModel.createBodyLayer().bakeRoot()), new MeerkatRenderState());
            case "midnight_parrotfish" -> pose(new ParrotfishRenderer.Model(ParrotfishRenderer.Model.layer().bakeRoot()), new ParrotfishRenderer.State(),
                    s -> s.isInWater = true);
            case "minnow" -> pose(new MinnowModel(MinnowModel.createBodyLayer().bakeRoot()), new MinnowRenderState(),
                    s -> s.isInWater = true);
            case "mole" -> pose(new MoleModel(MoleModel.createBodyLayer().bakeRoot()), new MoleRenderState());
            case "mole_crab" -> sprite(4, 16);
            case "moose" -> pose(new MooseModel(MooseModel.createBodyLayer().bakeRoot()), new MooseRenderState(),
                    s -> { s.male = true; s.rack = org.realisticworldgen.fabric.fauna.MooseRack.HARD; });
            case "mountain_goat" -> pose(new MountainGoatRenderer.Model(MountainGoatRenderer.Model.layer().bakeRoot()), new MountainGoatRenderer.State(),
                    s -> s.grounded = true);
            case "mudskipper" -> pose(new MudskipperModel(MudskipperModel.createBodyLayer().bakeRoot()), new MudskipperRenderState(),
                    s -> s.isInWater = true);
            case "musk_ox" -> pose(new MuskOxModel(MuskOxModel.createBodyLayer().bakeRoot()), new MuskOxRenderState());
            case "narwhal" -> pose(new NarwhalModel(NarwhalModel.createBodyLayer().bakeRoot()), new NarwhalRenderState(),
                    s -> { s.isInWater = true; s.tusked = true; s.twinTusked = "shiny".equals(form); });
            case "newt" -> pose(new NewtModel(NewtModel.createBodyLayer().bakeRoot()), new NewtRenderState());
            case "oarfish" -> pose(new OarfishRenderer.Model(OarfishRenderer.Model.layer().bakeRoot()), new OarfishRenderer.State(),
                    s -> s.isInWater = true);
            case "ocean_sunfish" -> pose(new SunfishRenderer.Model(SunfishRenderer.Model.layer().bakeRoot()), new SunfishRenderer.State(),
                    s -> s.isInWater = true);
            case "octopus" -> pose(new OctopusModel(OctopusModel.createBodyLayer().bakeRoot()), new OctopusRenderState(),
                    s -> s.isInWater = true);
            case "oilbird" -> pose(new OilbirdModel(OilbirdModel.layer().bakeRoot()), new OilbirdModel.Pose(8f, false));
            case "okapi" -> pose(new OkapiRenderer.Model(OkapiRenderer.Model.layer().bakeRoot()), new OkapiRenderer.State(),
                    s -> s.grounded = true);
            case "opossum" -> pose(new OpossumRenderer.Model(OpossumRenderer.Model.layer().bakeRoot()), new OpossumRenderer.State());
            case "orca" -> pose(new OrcaModel(OrcaModel.createBodyLayer().bakeRoot()), new OrcaRenderState(),
                    s -> s.isInWater = true);
            case "ostrich" -> pose(new OstrichModel(OstrichModel.createBodyLayer().bakeRoot(), false), new OstrichRenderState(),
                    s -> s.male = true);
            case "painted_turtle" -> pose(new PaintedTurtleModel(PaintedTurtleModel.createBodyLayer().bakeRoot()), new PaintedTurtleRenderState());
            case "pangolin" -> pose(new PangolinModel(PangolinModel.createBodyLayer().bakeRoot()), new PangolinRenderState());
            case "peacock_mantis_shrimp" -> pose(new MantisShrimpRenderer.Model(MantisShrimpRenderer.Model.layer().bakeRoot()), new MantisShrimpRenderer.State(),
                    s -> s.isInWater = true);
            case "pebble_toad" -> pose(new PebbleToadModel(PebbleToadModel.createBodyLayer().bakeRoot()), new PebbleToadRenderState());
            case "pike" -> pose(new PikeModel(PikeModel.createBodyLayer().bakeRoot()), new PikeRenderState(),
                    s -> s.isInWater = true);
            case "plains_zebra" -> pose(new PlainsZebraRenderer.Model(PlainsZebraRenderer.Model.layer().bakeRoot()), new PlainsZebraRenderer.State());
            case "platypus" -> pose(new PlatypusModel(PlatypusModel.createBodyLayer().bakeRoot()), new PlatypusRenderer.State(),
                    s -> s.isInWater = true);
            case "pocket_gopher" -> pose(new PocketGopherModel(PocketGopherModel.createBodyLayer().bakeRoot()), new PocketGopherRenderState());
            case "pond_snail" -> pose(new SnailModel(SnailModel.createBodyLayer().bakeRoot()), new SnailRenderState());
            case "ptarmigan" -> pose(new PtarmiganModel(PtarmiganModel.createBodyLayer().bakeRoot()), new PtarmiganRenderState());
            case "puddling_butterflies" -> single(new ButterflyModel(ButterflyModel.createBodyLayer().bakeRoot()), new FlockRenderState());
            case "pupfish" -> pose(new PupfishModel(PupfishModel.createBodyLayer().bakeRoot()), new PupfishRenderState(),
                    s -> { s.isInWater = true; s.blue = !"field_a".equals(form); });
            case "pyre_wisp" -> outer(OuterFaunaContent.Species.PYRE_WISP);
            case "quicksilver_lurker" -> pose(new LurkerModel(LurkerModel.createBodyLayer().bakeRoot()), new LurkerRenderer.State());
            case "raccoon" -> pose(new RaccoonModel(RaccoonModel.createBodyLayer().bakeRoot()), new RaccoonRenderState());
            case "red_crowned_crane" -> pose(new CraneRenderer.Model(CraneRenderer.Model.layer().bakeRoot()), new CraneRenderer.State(),
                    s -> s.grounded = true);
            case "red_deer" -> pose(new RedDeerModel(RedDeerModel.createBodyLayer().bakeRoot()), new RedDeerRenderState(),
                    s -> s.sex = RedDeerRenderState.Sex.STAG);
            case "red_kangaroo" -> pose(new KangarooRenderer.Model(KangarooRenderer.Model.layer().bakeRoot()), new KangarooRenderer.State(),
                    s -> s.grounded = true);
            case "red_panda" -> pose(new RedPandaRenderer.Model(RedPandaRenderer.Model.layer().bakeRoot()), new RedPandaRenderer.State());
            case "reef_shark" -> pose(new ReefSharkModel(ReefSharkModel.createBodyLayer().bakeRoot(), false), new ReefSharkRenderState(),
                    s -> s.isInWater = true);
            case "reindeer" -> pose(new ReindeerModel(ReindeerModel.createBodyLayer().bakeRoot()), new ReindeerRenderState());
            case "rhinoceros_hornbill" -> pose(new HornbillRenderer.Model(HornbillRenderer.Model.layer().bakeRoot()), new HornbillRenderer.State());
            case "rift_bound" -> outer(OuterFaunaContent.Species.RIFT_BOUND);
            case "ring_tailed_lemur" -> pose(new RingTailedLemurRenderer.Model(RingTailedLemurRenderer.Model.layer().bakeRoot()), new RingTailedLemurRenderer.State());
            case "river_otter" -> pose(new RiverOtterModel(RiverOtterModel.createBodyLayer().bakeRoot()), new RiverOtterRenderState(),
                    s -> s.isInWater = true);
            case "robin" -> pose(new RobinModel(RobinModel.createBodyLayer().bakeRoot()), new RobinRenderState());
            case "rock_dove" -> flock(pose(new RockDoveModel(RockDoveModel.createBodyLayer().bakeRoot()), new FlockRenderState(),
                    s -> s.count = 1));
            case "rock_hyrax" -> pose(new RockHyraxModel(RockHyraxModel.createBodyLayer().bakeRoot()), new RockHyraxRenderState());
            case "sable" -> pose(new SableModel(SableModel.createBodyLayer().bakeRoot()), new SableRenderState());
            case "saiga" -> pose(new SaigaModel(SaigaModel.createBodyLayer().bakeRoot()), new SaigaRenderState());
            case "sailfish" -> pose(new SailfishRenderer.Model(SailfishRenderer.Model.layer().bakeRoot()), new SailfishRenderer.State(),
                    s -> s.isInWater = true);
            case "satin_bowerbird" -> pose(new BowerbirdRenderer.Model(BowerbirdRenderer.Model.layer().bakeRoot()), new BowerbirdRenderer.State());
            case "sculpin" -> pose(new SculpinModel(SculpinModel.createBodyLayer().bakeRoot()), new SculpinRenderState(),
                    s -> s.isInWater = true);
            case "sea_otter" -> pose(new SeaOtterModel(SeaOtterModel.createBodyLayer().bakeRoot()), new SeaOtterRenderState(),
                    s -> s.isInWater = true);
            case "sea_slug" -> pose(new SeaSlugModel(SeaSlugModel.createBodyLayer().bakeRoot()), new SeaSlugRenderState());
            case "seahorse" -> pose(new SeahorseModel(SeahorseModel.createBodyLayer().bakeRoot()), new SeahorseRenderState(),
                    s -> s.isInWater = true);
            case "secretarybird" -> pose(new SecretarybirdRenderer.Model(SecretarybirdRenderer.Model.layer().bakeRoot()), new SecretarybirdRenderer.State());
            case "shoebill" -> pose(new ShoebillRenderer.Model(ShoebillRenderer.Model.layer().bakeRoot()), new ShoebillRenderer.State(),
                    s -> s.grounded = true);
            case "shrimp_swarm" -> single(new ShrimpSwarmModel(ShrimpSwarmModel.createBodyLayer().bakeRoot()), new ShrimpSwarmRenderState());
            case "sidewinder" -> pose(new SidewinderModel(SidewinderModel.createBodyLayer().bakeRoot()), new SidewinderRenderState());
            case "smoldered" -> smoldered();
            case "snow_bunting" -> flock(pose(new BuntingFlockModel(BuntingFlockModel.createBodyLayer().bakeRoot()), new FlockRenderState(),
                    s -> { s.count = 1; s.plumage = 1; }));
            case "snow_leopard" -> pose(new SnowLeopardModel(SnowLeopardModel.createBodyLayer().bakeRoot(), false), new SnowLeopardRenderState());
            case "snow_monkey" -> pose(new SnowMonkeyModel(SnowMonkeyModel.createBodyLayer().bakeRoot()), new SnowMonkeyRenderState());
            case "snowshoe_hare" -> pose(new SnowshoeHareModel(SnowshoeHareModel.createBodyLayer().bakeRoot(), false), new SnowshoeHareRenderState());
            case "snowy_owl" -> pose(new HuntingOwlModel(HuntingOwlModel.snowy().bakeRoot(), true), new HuntingOwlModel.State());
            case "soul_lantern" -> outer(OuterFaunaContent.Species.SOUL_LANTERN);
            case "southern_cassowary" -> pose(new CassowaryRenderer.Model(CassowaryRenderer.Model.layer().bakeRoot()), new CassowaryRenderer.State());
            case "spectacled_flying_fox" -> pose(new FlyingFoxRenderer.Model(FlyingFoxRenderer.Model.layer().bakeRoot()), new FlyingFoxRenderer.State());
            case "spider_monkey" -> pose(new SpiderMonkeyRenderer.Model(SpiderMonkeyRenderer.Model.layer().bakeRoot()), new SpiderMonkeyRenderer.State());
            case "spotted_garden_eel" -> pose(new GardenEelRenderer.Model(GardenEelRenderer.Model.layer().bakeRoot()), new GardenEelRenderer.State(),
                    s -> { s.isInWater = true; s.extension = 1f; });
            case "spotted_hyena" -> pose(new HyenaRenderer.Model(HyenaRenderer.Model.layer().bakeRoot()), new HyenaRenderer.State());
            case "springbok" -> pose(new SpringbokRenderer.Model(SpringbokRenderer.Model.layer().bakeRoot()), new SpringbokRenderer.State());
            case "squat_lobster" -> pose(new SquatLobsterModel(SquatLobsterModel.createBodyLayer().bakeRoot()), new SquatLobsterRenderState(),
                    s -> s.isInWater = true);
            case "squirrel" -> pose(new SquirrelModel(SquirrelModel.createBodyLayer().bakeRoot()), new SquirrelRenderState());
            case "star_nosed_mole" -> pose(new StarMoleRenderer.Model(StarMoleRenderer.Model.layer().bakeRoot()), new StarMoleRenderer.State(),
                    s -> s.grounded = true);
            case "star_weaver" -> outer(OuterFaunaContent.Species.STAR_WEAVER);
            case "starfish" -> sprite(4, 16);
            case "stoat" -> pose(new StoatRenderer.Model(StoatRenderer.Model.layer().bakeRoot()), new StoatRenderer.State());
            case "sturgeon" -> pose(new SturgeonModel(SturgeonModel.createBodyLayer().bakeRoot()), new SturgeonRenderState(),
                    s -> s.isInWater = true);
            case "sugar_glider" -> pose(new SugarGliderModel(SugarGliderModel.createBodyLayer().bakeRoot()), new SugarGliderRenderState());
            case "superb_lyrebird" -> pose(new LyrebirdRenderer.Model(LyrebirdRenderer.Model.layer().bakeRoot()), new LyrebirdRenderer.State());
            case "tapir" -> pose(new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot()), new TapirRenderer.State(),
                    s -> s.grounded = true);
            case "termite" -> pose(new TermiteModel(TermiteModel.createBodyLayer().bakeRoot()), new TermiteRenderState());
            case "texas_horned_lizard" -> pose(new HornedLizardRenderer.Model(HornedLizardRenderer.Model.layer().bakeRoot()), new HornedLizardRenderer.State(),
                    s -> s.grounded = true);
            case "thorny_devil" -> pose(new ThornyDevilRenderer.Model(ThornyDevilRenderer.Model.layer().bakeRoot()), new ThornyDevilRenderer.State(),
                    s -> s.grounded = true);
            case "three_toed_sloth" -> pose(new SlothRenderer.Model(SlothRenderer.Model.layer().bakeRoot()), new SlothRenderer.State());
            case "tiger" -> pose(new TigerRenderer.Model(TigerRenderer.a().bakeRoot(), false), new TigerRenderer.State(),
                    s -> { s.grounded = true; s.taiga = !form.equals("jungle") && !form.equals("field_a"); });
            case "upside_down_jellyfish" -> pose(new UpsideDownJellyfishModel(UpsideDownJellyfishModel.createBodyLayer().bakeRoot()), new UpsideDownJellyfishRenderState(),
                    s -> s.isInWater = true);
            case "veilwing" -> outer(OuterFaunaContent.Species.VEILWING);
            case "vicuna" -> pose(new VicunaModel(VicunaModel.createBodyLayer().bakeRoot(), false), new VicunaRenderState());
            case "walrus" -> pose(new WalrusModel(WalrusModel.createBodyLayer().bakeRoot()), new WalrusRenderState(),
                    s -> { s.isInWater = true; s.pairedExtraTusks = "shiny".equals(form); });
            case "wandering_albatross" -> pose(new AlbatrossRenderer.Model(AlbatrossRenderer.Model.layer().bakeRoot()), new AlbatrossRenderer.State(),
                    s -> s.grounded = true);
            case "whale" -> pose(new WhaleModel(WhaleModel.createBodyLayer().bakeRoot()), new WhaleRenderState(),
                    s -> s.isInWater = true);
            case "whale_shark" -> pose(new WhaleSharkModel(WhaleSharkModel.layer(false).bakeRoot()), new WhaleSharkRenderer.State(),
                    s -> s.isInWater = true);
            case "white_rhinoceros" -> pose(new RhinocerosModel(RhinocerosModel.createBodyLayer().bakeRoot(), false), new RhinocerosRenderState());
            case "wild_boar" -> pose(new WildBoarModel(WildBoarModel.createAdultLayer().bakeRoot()), new WildBoarRenderState(),
                    s -> s.male = true);
            case "wildebeest" -> pose(new WildebeestModel(WildebeestModel.createBodyLayer().bakeRoot()), new WildebeestRenderState());
            case "wolverine" -> pose(new WolverineRenderer.Model(WolverineRenderer.Model.layer().bakeRoot()), new WolverineRenderer.State());
            case "woodpecker" -> pose(new WoodpeckerModel(WoodpeckerModel.createBodyLayer().bakeRoot()), new WoodpeckerRenderState());
            case "yak" -> pose(new YakRenderer.Model(YakRenderer.Model.layer().bakeRoot()), new YakRenderer.State(),
                    s -> s.grounded = true);
            case "yellow_perch" -> pose(new YellowPerchModel(YellowPerchModel.createBodyLayer().bakeRoot()), new YellowPerchRenderState(),
                    s -> s.isInWater = true);
            case "yeti_crab_cluster" -> pose(new YetiCrabClusterModel(YetiCrabClusterModel.createBodyLayer().bakeRoot()), new YetiCrabClusterRenderState(),
                    s -> { s.count = 1; s.isInWater = true; });
            default -> null;
        };
    }
}
