package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Bison;
import org.realisticworldgen.fabric.fauna.BisonContent;

/** BIG FAUNA BF-I1. Draws the plains bison with the picked look B ({@link BisonModel}): the adult skin {@code bison.png} and the calf's own
 *  {@code bison_young.png}, both byte for byte the picked PNGs. A bull is the same model at the entity's scale 1.15 (the base renderer applies
 *  {@code state.scale}); the calf's size is in its layer (the pick's .45), so no age scale is applied here. */
public final class BisonRenderer extends AgeableMobRenderer<Bison,BisonRenderState,BisonModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"bison"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"bison"),"calf");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/bison/bison.png"),
            CALF=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/bison/bison_young.png");
    public static final float SHADOW=.9F;

    public BisonRenderer(EntityRendererProvider.Context context) {
        super(context,new BisonModel(context.bakeLayer(LAYER),false),new BisonModel(context.bakeLayer(CALF_LAYER),true),SHADOW);
    }

    /** Which skin: the calf's own, else the adult's. Pure. */
    public static Identifier skin(boolean baby) {return baby?CALF:TEXTURE;}

    @Override public Identifier getTextureLocation(BisonRenderState state) {return skin(state.isBaby);}
    @Override public BisonRenderState createRenderState() {return new BisonRenderState();}
    @Override public void extractRenderState(Bison bison,BisonRenderState state,float partialTicks) {
        super.extractRenderState(bison,state,partialTicks);
        state.from(bison,partialTicks);
    }

    /** The one call the {@code // SLOT BF-I1} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,BisonModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CALF_LAYER,BisonModel::createCalfLayer);
        EntityRenderers.register(ENTITY_RENDERER,BisonContent.BISON,BisonRenderer::new);
    }
}
