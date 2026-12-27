package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Moose;
import org.realisticworldgen.fabric.fauna.MooseContent;
import org.realisticworldgen.fabric.fauna.MooseRack;

/** BIG FAUNA BF-I2. Draws the moose with the picked look B ({@link MooseModel}): {@code moose.png} and the calf's own {@code moose_young.png} are byte
 *  for byte the picked PNGs; {@code moose_velvet.png} is the same typed grids under a palette of its own (the pick's palette card: "install adds velvet
 *  (swaps p x)"). A bull in hard bone wears {@code moose.png}; shed, a cow and a calf hide the palms ({@link MooseModel}). The calf is authored at its
 *  true size in its own layer, so no age scale is applied here. */
public final class MooseRenderer extends AgeableMobRenderer<Moose,MooseRenderState,MooseModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"moose"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"moose"),"calf");
    public static final Identifier HARD=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/moose/moose.png"),
            VELVET=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/moose/moose_velvet.png"),
            CALF=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/moose/moose_young.png");
    public static final float SHADOW=.9F;

    public MooseRenderer(EntityRendererProvider.Context context) {
        super(context,new MooseModel(context.bakeLayer(LAYER)),new MooseModel(context.bakeLayer(CALF_LAYER)),SHADOW);
    }

    /** Which skin: the calf's own, else the adult's by the rack (velvet in its own palette; hard bone and the shed/cow's hidden palms in the pick's). Pure. */
    public static Identifier skin(boolean baby,MooseRack rack) {return baby?CALF:rack==MooseRack.VELVET?VELVET:HARD;}

    @Override public Identifier getTextureLocation(MooseRenderState state) {return skin(state.isBaby,state.rack);}
    @Override public MooseRenderState createRenderState() {return new MooseRenderState();}
    @Override public void extractRenderState(Moose moose,MooseRenderState state,float partialTicks) {
        super.extractRenderState(moose,state,partialTicks);
        state.from(moose);
        state.graze=moose.graze(partialTicks);
        state.grazeApproach=moose.grazeApproach();
        state.shore(moose.shore(),partialTicks);
        state.lick=moose.lick(partialTicks);
        state.saltLayers=moose.saltLayers();
    }

    /** The one call the {@code // SLOT BF-I2} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,MooseModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CALF_LAYER,MooseModel::createCalfLayer);
        EntityRenderers.register(ENTITY_RENDERER,MooseContent.MOOSE,MooseRenderer::new);
    }
}
