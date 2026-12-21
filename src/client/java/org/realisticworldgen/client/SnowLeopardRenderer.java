package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.SnowLeopard;
import org.realisticworldgen.fabric.fauna.SnowLeopardContent;

/** BIG FAUNA BF-I3. Draws the snow leopard with the picked look B ({@link SnowLeopardModel}) in the picked skins, byte for byte: {@code snow_leopard.png}
 *  for an adult and the cub's own {@code snow_leopard_young.png}. An {@link AgeableMobRenderer} because the cub is its own 12-box build at true size
 *  (its hitbox is the small one, {@link SnowLeopard#CUB} of the adult's), so no age scale is applied here. */
public final class SnowLeopardRenderer extends AgeableMobRenderer<SnowLeopard,SnowLeopardRenderState,SnowLeopardModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"snow_leopard"),"main");
    public static final ModelLayerLocation CUB_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"snow_leopard"),"cub");
    public static final Identifier ADULT=skin("snow_leopard"),CUB=skin("snow_leopard_young");
    public static final float SHADOW=.4F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/snow_leopard/"+name+".png");
    }

    public SnowLeopardRenderer(EntityRendererProvider.Context context) {
        super(context,new SnowLeopardModel(context.bakeLayer(LAYER),false),new SnowLeopardModel(context.bakeLayer(CUB_LAYER),true),SHADOW);
    }

    /** Which skin: the cub's own, else the adult's. Pure. */
    public static Identifier skin(boolean baby) {return baby?CUB:ADULT;}

    @Override public Identifier getTextureLocation(SnowLeopardRenderState state) {return skin(state.isBaby);}
    @Override public SnowLeopardRenderState createRenderState() {return new SnowLeopardRenderState();}
    @Override public void extractRenderState(SnowLeopard cat,SnowLeopardRenderState state,float partialTicks) {
        super.extractRenderState(cat,state,partialTicks);
        state.from(cat,state.walkAnimationSpeed);
        state.ledge(cat.lyingTicks(),cat.sleepingTicks(),partialTicks);
    }

    /** The one call the {@code // SLOT BF-I3} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,SnowLeopardModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CUB_LAYER,SnowLeopardModel::createCubLayer);
        EntityRenderers.register(ENTITY_RENDERER,SnowLeopardContent.SNOW_LEOPARD,SnowLeopardRenderer::new);
    }
}
