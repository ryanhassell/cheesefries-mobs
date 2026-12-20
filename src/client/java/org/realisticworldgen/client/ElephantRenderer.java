package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Elephant;
import org.realisticworldgen.fabric.fauna.ElephantContent;

/** BIG FAUNA BF-I6. Draws the elephant with the picked look B ({@link ElephantModel}) in the picked skins, byte for byte: {@code elephant.png} for an adult (a bull
 *  is the same model at the entity's scale 1.15) and the calf's own {@code elephant_young.png}. An {@link AgeableMobRenderer} because the calf is its own 13-box
 *  build at true size (its hitbox is the small one, {@code .35} of the adult's), so no age scale is applied here. */
public final class ElephantRenderer extends AgeableMobRenderer<Elephant,ElephantRenderState,ElephantModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"elephant"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"elephant"),"calf");
    public static final Identifier ADULT=skin("elephant"),CALF=skin("elephant_young");
    public static final float SHADOW=1.3F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/elephant/"+name+".png");
    }

    public ElephantRenderer(EntityRendererProvider.Context context) {
        super(context,new ElephantModel(context.bakeLayer(LAYER)),new ElephantModel(context.bakeLayer(CALF_LAYER)),SHADOW);
    }

    /** Which skin: the calf's own, else the adult's. Pure. */
    public static Identifier skin(boolean baby) {return baby?CALF:ADULT;}

    @Override public Identifier getTextureLocation(ElephantRenderState state) {return skin(state.isBaby);}
    @Override public ElephantRenderState createRenderState() {return new ElephantRenderState();}
    @Override public void extractRenderState(Elephant elephant,ElephantRenderState state,float partialTicks) {
        super.extractRenderState(elephant,state,partialTicks);
        state.from(elephant,partialTicks);
    }

    /** The one call the {@code // SLOT BF-I6} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,ElephantModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CALF_LAYER,ElephantModel::createCalfLayer);
        EntityRenderers.register(ENTITY_RENDERER,ElephantContent.ELEPHANT,ElephantRenderer::new);
    }
}
