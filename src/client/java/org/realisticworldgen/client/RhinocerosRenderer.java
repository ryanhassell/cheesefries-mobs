package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.RhinoContent;
import org.realisticworldgen.fabric.fauna.WhiteRhinoceros;

/** LARGE FAUNA 2, LF2-B2. Draws the white rhinoceros with the accepted detail look ({@link RhinocerosModel}): the adult skin {@code white_rhinoceros.png}
 *  and the calf's own {@code white_rhinoceros_young.png} (the accepted art, with the four legs' back faces typed at install). The calf's size is in its
 *  layer, so no age scale is applied here. */
public final class RhinocerosRenderer extends AgeableMobRenderer<WhiteRhinoceros,RhinocerosRenderState,RhinocerosModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"white_rhinoceros"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"white_rhinoceros"),"calf");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/white_rhinoceros/white_rhinoceros.png"),
            CALF=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/white_rhinoceros/white_rhinoceros_young.png");
    public static final float SHADOW=.9F;

    public RhinocerosRenderer(EntityRendererProvider.Context context) {
        super(context,new RhinocerosModel(context.bakeLayer(LAYER),false),new RhinocerosModel(context.bakeLayer(CALF_LAYER),true),SHADOW);
    }

    /** Which skin: the calf's own, else the adult's. Pure. */
    public static Identifier skin(boolean baby) {return baby?CALF:TEXTURE;}

    @Override public Identifier getTextureLocation(RhinocerosRenderState state) {return skin(state.isBaby);}
    @Override public RhinocerosRenderState createRenderState() {return new RhinocerosRenderState();}
    @Override public void extractRenderState(WhiteRhinoceros rhino,RhinocerosRenderState state,float partialTicks) {
        super.extractRenderState(rhino,state,partialTicks);
        state.from(rhino,partialTicks);
    }

    /** The one call the {@code // SLOT LF2-B2} line of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,RhinocerosModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CALF_LAYER,RhinocerosModel::createCalfLayer);
        EntityRenderers.register(ENTITY_RENDERER,RhinoContent.WHITE_RHINOCEROS,RhinocerosRenderer::new);
    }
}
