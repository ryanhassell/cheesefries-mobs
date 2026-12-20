package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Giraffe;
import org.realisticworldgen.fabric.fauna.GiraffeContent;

/** LARGE FAUNA 2 LF2-B1. Draws the giraffe with the accepted look A "reticulated" ({@link GiraffeModel}): the cow {@code giraffe.png}, the bull
 *  {@code giraffe_bull.png} (the patch ramp one step darker, bald ossicone tops) and the calf {@code giraffe_young.png}, all byte for byte the accepted
 *  PNGs. A bull is the same model at the entity's scale 1.08 (the base renderer applies {@code state.scale}); the calf's size is in its model (.46), so no
 *  age scale is applied here. */
public final class GiraffeRenderer extends AgeableMobRenderer<Giraffe,GiraffeRenderState,GiraffeModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"giraffe"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"giraffe"),"calf");
    public static final Identifier COW=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/giraffe/giraffe.png"),
            BULL=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/giraffe/giraffe_bull.png"),
            CALF=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/giraffe/giraffe_young.png");
    public static final float SHADOW=.9F;

    public GiraffeRenderer(EntityRendererProvider.Context context) {
        super(context,new GiraffeModel(context.bakeLayer(LAYER),false),new GiraffeModel(context.bakeLayer(CALF_LAYER),true),SHADOW);
    }

    /** Which skin: the calf own, else the bull or the cow. Pure. */
    public static Identifier skin(boolean baby,boolean male) {return baby?CALF:male?BULL:COW;}

    @Override public Identifier getTextureLocation(GiraffeRenderState state) {return skin(state.isBaby,state.male);}
    @Override public GiraffeRenderState createRenderState() {return new GiraffeRenderState();}
    @Override public void extractRenderState(Giraffe giraffe,GiraffeRenderState state,float partialTicks) {
        super.extractRenderState(giraffe,state,partialTicks);
        state.from(giraffe,partialTicks);
    }

    /** The one call {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,GiraffeModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CALF_LAYER,GiraffeModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,GiraffeContent.GIRAFFE,GiraffeRenderer::new);
    }
}
