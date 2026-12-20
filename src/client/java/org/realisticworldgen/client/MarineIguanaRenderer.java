package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.MarineIguana;
import org.realisticworldgen.fabric.fauna.MarineIguanaContent;

/** BIG FAUNA BF-I10. Draws the marine iguana with the picked look B ({@link MarineIguanaModel}) in the picked skins, byte for byte: {@code marine_iguana.png}
 *  for an adult and the hatchling's own {@code marine_iguana_young.png}. An {@link AgeableMobRenderer} because the hatchling is its own 9-box build at true size
 *  (its hitbox is the small one, {@code .35} of the adult's), so no age scale is applied here; a female is the same rig at the entity's {@code .85} scale. */
public final class MarineIguanaRenderer extends AgeableMobRenderer<MarineIguana,MarineIguanaRenderState,MarineIguanaModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"marine_iguana"),"main");
    public static final ModelLayerLocation HATCHLING_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"marine_iguana"),"hatchling");
    public static final Identifier ADULT=skin("marine_iguana"),HATCHLING=skin("marine_iguana_young"),MALE=skin("marine_iguana_male");
    public static final float SHADOW=.22F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/marine_iguana/"+name+".png");
    }

    public MarineIguanaRenderer(EntityRendererProvider.Context context) {
        super(context,new MarineIguanaModel(context.bakeLayer(LAYER)),new MarineIguanaModel(context.bakeLayer(HATCHLING_LAYER)),SHADOW);
    }

    /** Which skin: the hatchling's own, else the adult's. Pure. */
    public static Identifier skin(boolean baby) {return baby?HATCHLING:ADULT;}
    /** Which skin of an adult or a hatchling: the hatchling has one coat; a male IN BREEDING DRESS wears the rust and teal palette of the same typed grids (the black skin the rest of the year, as the real animal). Pure. */
    public static Identifier skin(boolean baby,boolean male,boolean breeding) {return baby?HATCHLING:male&&breeding?MALE:ADULT;}

    @Override public Identifier getTextureLocation(MarineIguanaRenderState state) {return skin(state.isBaby,state.male,state.breeding);}
    @Override public MarineIguanaRenderState createRenderState() {return new MarineIguanaRenderState();}
    @Override public void extractRenderState(MarineIguana iguana,MarineIguanaRenderState state,float partialTicks) {
        super.extractRenderState(iguana,state,partialTicks);
        state.from(iguana,state.walkAnimationSpeed,partialTicks);
    }

    /** The one call the {@code // SLOT BF-I10} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,MarineIguanaModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(HATCHLING_LAYER,MarineIguanaModel::createHatchlingLayer);
        EntityRenderers.register(ENTITY_RENDERER,MarineIguanaContent.MARINE_IGUANA,MarineIguanaRenderer::new);
    }
}
