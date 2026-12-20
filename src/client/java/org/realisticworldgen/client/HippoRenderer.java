package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Hippo;
import org.realisticworldgen.fabric.fauna.HippoContent;

/** BIG FAUNA BF-I7. Draws the hippo with the picked look B ({@link HippoModel}) in the picked skins, byte for byte: {@code hippo.png} for an adult and the
 *  calf's own {@code hippo_young.png}. An {@link AgeableMobRenderer} because the calf is its own 12-box build at true size (its hitbox is the small one,
 *  {@code .35} of the adult's), so no age scale is applied here. */
public final class HippoRenderer extends AgeableMobRenderer<Hippo,HippoRenderState,HippoModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"hippo"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"hippo"),"calf");
    public static final Identifier ADULT=skin("hippo"),CALF=skin("hippo_young");
    public static final float SHADOW=.9F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/hippo/"+name+".png");
    }

    public HippoRenderer(EntityRendererProvider.Context context) {
        super(context,new HippoModel(context.bakeLayer(LAYER)),new HippoModel(context.bakeLayer(CALF_LAYER)),SHADOW);
    }

    /** Which skin: the calf's own, else the adult's. Pure. */
    public static Identifier skin(boolean baby) {return baby?CALF:ADULT;}

    @Override public Identifier getTextureLocation(HippoRenderState state) {return skin(state.isBaby);}
    @Override public HippoRenderState createRenderState() {return new HippoRenderState();}
    @Override public void extractRenderState(Hippo hippo,HippoRenderState state,float partialTicks) {
        super.extractRenderState(hippo,state,partialTicks);
        state.from(hippo,state.walkAnimationSpeed,partialTicks);
    }

    /** The one call the {@code // SLOT BF-I7} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,HippoModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CALF_LAYER,HippoModel::createCalfLayer);
        EntityRenderers.register(ENTITY_RENDERER,HippoContent.HIPPO,HippoRenderer::new);
    }
}
