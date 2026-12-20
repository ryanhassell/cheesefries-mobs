package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;

/** BIG FAUNA (BF-G0). The client half of the ten big animals' slots, called once from {@link PlanetClient}. It is empty on
 *  purpose: a big animal reaches the client only with its install card (BF-I<n>), which adds ONE line here, in a block opened by
 *  a {@code // SLOT BF-I<n>} comment and separated by a blank line (the {@link SmallFaunaClient} way), registering its model
 *  layer and its renderer. Until the install there is no renderer, and the animal does not reach main (BIG-FAUNA 2.5). */
public final class BigFaunaClient {
    private BigFaunaClient() {}

    /** Called once from {@link PlanetClient}. */
    public static void register() {
        // SLOT BF-I1: the bison's picked look B (both model layers and the renderer).
        BisonRenderer.register();

        // SLOT BF-I2: the moose's picked look B (both model layers and the renderer; the temporary horse renderer of BF-B2 is gone).
        MooseRenderer.register();

        // SLOT BF-I3: the snow leopard's picked look B (both model layers and the renderer).
        SnowLeopardRenderer.register();

        // SLOT BF-I4: the grey seal's picked look A, its model layers and its renderer.
        GreySealRenderer.registerLayers();
        EntityRenderers.register(ENTITY_RENDERER,org.realisticworldgen.fabric.fauna.GreySealContent.GREY_SEAL,GreySealRenderer::new);

        // SLOT BF-I5: the saiga's picked look B (both model layers and the renderer; no temporary renderer existed).
        SaigaRenderer.register();

        // SLOT BF-I6: the elephant's picked look B (both model layers and the renderer; no temporary renderer existed).
        ElephantRenderer.register();

        // SLOT BF-I7: the hippo's picked look B (both model layers and the renderer; no temporary renderer existed).
        HippoRenderer.register();

        // SLOT BF-I8: the crocodile's picked look B (both model layers and the renderer; no temporary renderer existed).
        CrocodileRenderer.register();

        // SLOT BF-I10: the marine iguana's picked look B (both model layers and the renderer; no temporary renderer existed).
        MarineIguanaRenderer.register();

        // SLOT BF-I9: the Andean condor's picked look A (its model layer and the renderer; no temporary renderer existed).
        CondorRenderer.register();

        // SLOT PF-D1c: the marmot's picked look B (both model layers and the renderer).
        MarmotRenderer.register();
        // SLOT LF2-B1: the giraffe's accepted look A (cow, bull and calf skins, the model layers and the renderer).
        GiraffeRenderer.register();
        // SLOT LF2-B2: the white rhinoceros's accepted detail look (both model layers and the renderer).
        RhinocerosRenderer.register();
        // SLOT LF2-B3: the wildebeest's accepted look (both model layers and the renderer).
        WildebeestRenderer.register();
        LionRenderer.register();
        // SLOT LF2-B5: the ostrich's accepted look A (cock, hen and chick; both model layers and the renderer).
        OstrichRenderer.register();
    }
}
