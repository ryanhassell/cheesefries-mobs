package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Ostrich;
import org.realisticworldgen.fabric.fauna.OstrichContent;

/** LARGE FAUNA 2, LF2-B5. Draws the ostrich with the accepted look A ({@link OstrichModel}): the cock's {@code ostrich.png}, the hen's {@code ostrich_hen.png} (the
 *  cock's grid in the grey-brown palette) and the chick's {@code ostrich_young.png}, all byte for byte the accepted PNGs. The chick is its own layer at its own size
 *  (hitbox .27 x .66), so no age scale is applied. */
public final class OstrichRenderer extends AgeableMobRenderer<Ostrich,OstrichRenderState,OstrichModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"ostrich"),"main");
    public static final ModelLayerLocation CHICK_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"ostrich"),"chick");
    public static final Identifier COCK=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/ostrich/ostrich.png"),
            HEN=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/ostrich/ostrich_hen.png"),
            CHICK=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/ostrich/ostrich_young.png");
    public static final float SHADOW=.6F;

    public OstrichRenderer(EntityRendererProvider.Context context) {
        super(context,new OstrichModel(context.bakeLayer(LAYER),false),new OstrichModel(context.bakeLayer(CHICK_LAYER),true),SHADOW);
    }

    /** Which skin: the chick's own, else the cock's or the hen's. Pure. */
    public static Identifier skin(boolean baby,boolean male) {return baby?CHICK:male?COCK:HEN;}

    @Override public Identifier getTextureLocation(OstrichRenderState state) {return skin(state.isBaby,state.male);}
    @Override public OstrichRenderState createRenderState() {return new OstrichRenderState();}
    @Override public void extractRenderState(Ostrich ostrich,OstrichRenderState state,float partialTicks) {
        super.extractRenderState(ostrich,state,partialTicks);
        state.from(ostrich);
    }

    /** The one call the {@code // SLOT LF2-B5} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,OstrichModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CHICK_LAYER,OstrichModel::createChickLayer);
        EntityRenderers.register(ENTITY_RENDERER,OstrichContent.OSTRICH,OstrichRenderer::new);
    }
}
