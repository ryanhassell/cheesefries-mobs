package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Wildebeest;
import org.realisticworldgen.fabric.fauna.WildebeestContent;

/** LARGE FAUNA 2, LF2-B3. Draws the wildebeest with the accepted look ({@link WildebeestModel}): the adult skin {@code wildebeest.png} and the calf's own
 *  {@code wildebeest_young.png}, both byte for byte the accepted PNGs. The calf's size is in its layer (the look's .45), so no age scale is applied here. */
public final class WildebeestRenderer extends AgeableMobRenderer<Wildebeest,WildebeestRenderState,WildebeestModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"wildebeest"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"wildebeest"),"calf");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/wildebeest/wildebeest.png"),
            CALF=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/wildebeest/wildebeest_young.png");
    public static final float SHADOW=.8F;

    public WildebeestRenderer(EntityRendererProvider.Context context) {
        super(context,new WildebeestModel(context.bakeLayer(LAYER)),new WildebeestModel(context.bakeLayer(CALF_LAYER)),SHADOW);
    }

    /** Which skin: the calf's own, else the adult's. Pure. */
    public static Identifier skin(boolean baby) {return baby?CALF:TEXTURE;}

    @Override public Identifier getTextureLocation(WildebeestRenderState state) {return skin(state.isBaby);}
    @Override public WildebeestRenderState createRenderState() {return new WildebeestRenderState();}
    @Override public void extractRenderState(Wildebeest wildebeest,WildebeestRenderState state,float partialTicks) {
        super.extractRenderState(wildebeest,state,partialTicks);
        state.from(wildebeest,partialTicks);
    }

    /** The one call the {@code // SLOT LF2-B3} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,WildebeestModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CALF_LAYER,WildebeestModel::createCalfLayer);
        EntityRenderers.register(ENTITY_RENDERER,WildebeestContent.WILDEBEEST,WildebeestRenderer::new);
    }
}
