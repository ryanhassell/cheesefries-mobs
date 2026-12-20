package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Crocodile;
import org.realisticworldgen.fabric.fauna.CrocodileContent;

/** BIG FAUNA BF-I8. Draws the Nile crocodile with the picked look B ({@link CrocodileModel}) in the picked skins, byte for byte: {@code crocodile.png} for an adult and the
 *  hatchling's own {@code crocodile_young.png}. An {@link AgeableMobRenderer} because the hatchling is its own 11-box build at true size (its hitbox is the small one,
 *  {@code .2} of the adult's), so no age scale is applied here. Both sexes are the one size (design 1.9: 3.6 m across both sexes). */
public final class CrocodileRenderer extends AgeableMobRenderer<Crocodile,CrocodileRenderState,CrocodileModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"crocodile"),"main");
    public static final ModelLayerLocation HATCHLING_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"crocodile"),"hatchling");
    public static final Identifier ADULT=skin("crocodile"),HATCHLING=skin("crocodile_young");
    public static final float SHADOW=.6F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/crocodile/"+name+".png");
    }

    public CrocodileRenderer(EntityRendererProvider.Context context) {
        super(context,new CrocodileModel(context.bakeLayer(LAYER)),new CrocodileModel(context.bakeLayer(HATCHLING_LAYER)),SHADOW);
    }

    /** Which skin: the hatchling's own, else the adult's. Pure. */
    public static Identifier skin(boolean baby) {return baby?HATCHLING:ADULT;}

    @Override public Identifier getTextureLocation(CrocodileRenderState state) {return skin(state.isBaby);}
    @Override public CrocodileRenderState createRenderState() {return new CrocodileRenderState();}
    @Override public void extractRenderState(Crocodile croc,CrocodileRenderState state,float partialTicks) {
        super.extractRenderState(croc,state,partialTicks);
        state.from(croc,state.walkAnimationSpeed,partialTicks);
    }

    /** The one call the {@code // SLOT BF-I8} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,CrocodileModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(HATCHLING_LAYER,CrocodileModel::createHatchlingLayer);
        EntityRenderers.register(ENTITY_RENDERER,CrocodileContent.CROCODILE,CrocodileRenderer::new);
    }
}
