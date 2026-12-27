package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.GreySeal;

public final class GreySealRenderer extends AgeableMobRenderer<GreySeal,GreySealRenderState,GreySealModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"grey_seal"),"main");
    public static final ModelLayerLocation PUP_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"grey_seal"),"pup");
    public static final Identifier ADULT=skin("grey_seal"),COW=skin("grey_seal_cow"),PUP=skin("grey_seal_pup");
    private static final Identifier ADULT_SLEEP=skin("grey_seal_sleep"),COW_SLEEP=skin("grey_seal_cow_sleep"),
            PUP_SLEEP=skin("grey_seal_pup_sleep");
    public static final float SHADOW=.5F;
    /** The walk animation speed (0..1) above which an out-of-water seal galumphs. */
    public static final float MOVING_AT=GreySeal.RenderClock.MOVING_AT;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/grey_seal/"+name+".png");
    }

    public GreySealRenderer(EntityRendererProvider.Context context) {
        super(context,new GreySealModel(context.bakeLayer(LAYER)),new GreySealModel(context.bakeLayer(PUP_LAYER)),SHADOW);
    }

    /** The layers, for the slot line: {@code BigFaunaClient} calls this. */
    public static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(LAYER,GreySealModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(PUP_LAYER,GreySealModel::createPupLayer);
    }

    public static Identifier textureFor(boolean pup,boolean male) {return pup?PUP:male?ADULT:COW;}
    public static Identifier textureFor(boolean pup,boolean male,boolean closed) {
        return closed?(pup?PUP_SLEEP:male?ADULT_SLEEP:COW_SLEEP):textureFor(pup,male);
    }

    @Override public Identifier getTextureLocation(GreySealRenderState state) {
        return textureFor(state.isBaby,state.male,state.eyesClosed());
    }
    @Override public GreySealRenderState createRenderState() {return new GreySealRenderState();}
    @Override public void extractRenderState(GreySeal seal,GreySealRenderState state,float partialTicks) {
        super.extractRenderState(seal,state,partialTicks);
        state.from(seal,partialTicks);
    }
}
