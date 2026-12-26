package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.Reindeer;

/** R300, GOLD PASS. Draws a reindeer with its model ({@link ReindeerModel}) and its typed skin.
 *
 *  Two baked layers: the calf has its OWN mesh and its own skin (it was the adult drawn at .55). The calf's mesh stands on
 *  the adult's leg lengths, so its scale is still applied in {@link #scale} -- see {@link #CALF}. */
public final class ReindeerRenderer extends AgeableMobRenderer<Reindeer,ReindeerRenderState,ReindeerModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"reindeer"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"reindeer"),"calf");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/reindeer.png"),
            CALF_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/reindeer_calf.png");

    public ReindeerRenderer(EntityRendererProvider.Context context) {
        super(context,new ReindeerModel(context.bakeLayer(LAYER),false),new ReindeerModel(context.bakeLayer(CALF_LAYER),true),.75F);
    }
    @Override public Identifier getTextureLocation(ReindeerRenderState state) {return state.isBaby?CALF_TEXTURE:TEXTURE;}
    @Override public ReindeerRenderState createRenderState() {return new ReindeerRenderState();}
    @Override public void extractRenderState(Reindeer entity,ReindeerRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.run=Mth.lerp(partialTicks,entity.runO,entity.run);
        state.alert=Mth.lerp(partialTicks,entity.alertO,entity.alert);
        // Keep the powder cue on its server tick. Interpolate only the return to rest.
        float live=entity.diggingNow();
        state.dig=live>0?live:Mth.lerp(partialTicks,entity.digO,entity.dig);
        // A calf carries none whatever its parent did.
        state.antlered=entity.antlered()&&!entity.isBaby();
        state.individual=MobAnimations.individual(entity.getUUID());
    }

    /** How big a calf is drawn beside a grown one. The calf's mesh is built on the adult's leg lengths, and the scale is
     *  applied HERE rather than at bake time, and that matters: at this point in the render the pose stack's origin is the animal's own feet, so scaling about
     *  it leaves the calf standing on the ground. A mesh scaled at bake time is scaled about the model origin, which is
     *  twenty-four units ABOVE the feet, and the calf floats two thirds of a block in the air. */
    public static final float CALF=.60F;

    @Override protected void scale(ReindeerRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(CALF,CALF,CALF);
    }
    @Override protected float getShadowRadius(ReindeerRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?CALF:1);
    }
}
