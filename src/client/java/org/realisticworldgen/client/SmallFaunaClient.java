package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;

/** SMALL FAUNA (SF-1). The client half of the animals' slots: one empty renderer method per animal, called from
 *  {@link PlanetClient}. An animal's card fills ONLY its own method with one line, {@code FaunaTempRenderer.register(id, TYPE)}
 *  (the shrimp swarm drew with {@code FaunaSwarmRenderer} until SF-26); an install card (GATE: LOOK) later replaces that line with the
 *  picked look. Each slot opens with a {@code // SLOT <id> (SF-<n>)} comment and is separated by a blank line, so every card's
 *  change is its own hunk. */
public final class SmallFaunaClient {
    private SmallFaunaClient() {}

    /** Called once from {@link PlanetClient}. */
    public static void register() {
        flounder();
        minnow();
        brookTrout();
        yellowPerch();
        bluegill();
        catfish();
        herring();
        mudskipper();
        eel();
        sculpin();
        archerfish();
        shrimp();
        newt();
        earthworm();
        lizard();
        paintedTurtle();
        sable();
        FaunaTwoClient.register();
        canary();
        flockLayer();
    }

    // SLOT flounder (SF-4)
    static void flounder() {
        ModelLayerRegistry.registerModelLayer(FlounderRenderer.LAYER,FlounderModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.SmallFaunaContent.FLOUNDER,FlounderRenderer::new);
    }

    // SLOT minnow (SF-5)
    static void minnow() {
        ModelLayerRegistry.registerModelLayer(MinnowRenderer.LAYER,MinnowModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.MINNOW,MinnowRenderer::new);
    }

    // SLOT brook_trout (SF-6)
    static void brookTrout() {
        ModelLayerRegistry.registerModelLayer(BrookTroutRenderer.LAYER,BrookTroutModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.BrookTroutContent.BROOK_TROUT,BrookTroutRenderer::new);
    }

    // SLOT yellow_perch (SF-7)
    static void yellowPerch() {
        ModelLayerRegistry.registerModelLayer(YellowPerchRenderer.LAYER,YellowPerchModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.YELLOW_PERCH,YellowPerchRenderer::new);
    }

    // SLOT bluegill (SF-8)
    static void bluegill() {
        ModelLayerRegistry.registerModelLayer(BluegillRenderer.LAYER,BluegillModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.BLUEGILL,BluegillRenderer::new);
    }

    // SLOT catfish (SF-9)
    static void catfish() {
        ModelLayerRegistry.registerModelLayer(CatfishRenderer.LAYER,CatfishModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.CatfishContent.CATFISH,CatfishRenderer::new);
    }

    // SLOT herring (SF-10)
    static void herring() {
        ModelLayerRegistry.registerModelLayer(HerringRenderer.LAYER,HerringModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.HerringContent.HERRING,HerringRenderer::new);
    }

    // SLOT mudskipper (SF-11)
    static void mudskipper() {
        ModelLayerRegistry.registerModelLayer(MudskipperRenderer.LAYER,MudskipperModel::createBodyLayer);
        EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.MUDSKIPPER,MudskipperRenderer::new);
    }

    // SLOT eel (SF-12)
    static void eel() {
        // SF-26: the picked look B (EelModel, the dry and the wet skin).
        ModelLayerRegistry.registerModelLayer(EelRenderer.LAYER,EelModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.EelContent.EEL,EelRenderer::new);
    }

    // SLOT sculpin (SF-13)
    static void sculpin() {
        ModelLayerRegistry.registerModelLayer(SculpinRenderer.LAYER,SculpinModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SculpinContent.SCULPIN,SculpinRenderer::new);
    }

    // SLOT archerfish (SF-14)
    static void archerfish() {
        ModelLayerRegistry.registerModelLayer(ArcherfishRenderer.LAYER,ArcherfishModel::createBodyLayer);
        EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.ARCHERFISH,ArcherfishRenderer::new);
    }

    // SLOT shrimp (SF-15)
    static void shrimp() {
        // SF-26: the picked look A (ShrimpSwarmModel: twelve shrimp in one model, the cap and the cull of SwarmDraw).
        ModelLayerRegistry.registerModelLayer(ShrimpSwarmModel.LAYER,ShrimpSwarmModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.SHRIMP_SWARM,ShrimpSwarmRenderer::new);
    }

    // SLOT newt (SF-16)
    static void newt() {
        ModelLayerRegistry.registerModelLayer(NewtRenderer.LAYER,NewtModel::createBodyLayer);
        EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.NEWT,NewtRenderer::new);
    }

    // SLOT earthworm (SF-17)
    static void earthworm() {FlatSpriteRenderer.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.EARTHWORM,FlatSpriteRenderer.EARTHWORM);}

    // SLOT lizard (SF-18)
    static void lizard() {
        ModelLayerRegistry.registerModelLayer(LizardRenderer.LAYER,LizardModel::createBodyLayer);
        EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.LIZARD,LizardRenderer::new);
        LavaLizardRenderer.register();
    }

    // SLOT painted_turtle (SF-19)
    static void paintedTurtle() {
        ModelLayerRegistry.registerModelLayer(PaintedTurtleRenderer.LAYER,PaintedTurtleModel::createBodyLayer);
        EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.PAINTED_TURTLE,PaintedTurtleRenderer::new);
    }

    // SLOT sable (SF-20)
    static void sable() {
        ModelLayerRegistry.registerModelLayer(SableRenderer.LAYER,SableModel::createBodyLayer);
        EntityRendererRegistry.register(org.realisticworldgen.fabric.fauna.SmallFaunaContent.SABLE,SableRenderer::new);
    }

    // SF2-4: the shared temporary flock model (each flock species registers its renderer type with FlockRenderer.register).
    static void flockLayer() {
        ModelLayerRegistry.registerModelLayer(FlockModel.LAYER,FlockModel::createBodyLayer);
    }

    /** PF-CAN-B: the canary, its chick rig and its renderer. */
    static void canary() {
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(CanaryRenderer.LAYER,CanaryModel::createBodyLayer);
        net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(CanaryRenderer.CHICK_LAYER,CanaryModel::createChickLayer);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                org.realisticworldgen.fabric.fauna.CanaryContent.CANARY,CanaryRenderer::new);
    }
}
