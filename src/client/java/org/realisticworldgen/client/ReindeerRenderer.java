package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.Reindeer;

/** R300. Draws a reindeer with its model ({@link ReindeerModel}) and its authored skin.
 *
 *  A plain {@link MobRenderer} with the calf's scale applied in {@link #scale} -- see {@link #CALF} -- and a calf
 *  carrying no antlers drawn by the model's own visibility flag rather than by a second layer. */
public final class ReindeerRenderer extends MobRenderer<Reindeer,ReindeerRenderState,ReindeerModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"reindeer"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/reindeer.png");

    public ReindeerRenderer(EntityRendererProvider.Context context) {
        super(context,new ReindeerModel(context.bakeLayer(LAYER)),.75F);
    }
    @Override public Identifier getTextureLocation(ReindeerRenderState state) {return TEXTURE;}
    @Override public ReindeerRenderState createRenderState() {return new ReindeerRenderState();}
    @Override public void extractRenderState(Reindeer entity,ReindeerRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.run=Mth.lerp(partialTicks,entity.runO,entity.run);
        state.alert=Mth.lerp(partialTicks,entity.alertO,entity.alert);
        // The dig is the server's own phase and is NOT interpolated: the head is down on the tick the snow flies.
        state.dig=entity.diggingNow();
        // A calf carries none whatever its parent did.
        state.antlered=entity.antlered()&&!entity.isBaby();
        state.individual=MobAnimations.individual(entity.getUUID());
    }

    /** How big a calf is drawn beside a grown one. The scale is applied HERE rather than through a second baked layer,
     *  and that matters: at this point in the render the pose stack's origin is the animal's own feet, so scaling about
     *  it leaves the calf standing on the ground. A mesh scaled at bake time is scaled about the model origin, which is
     *  twenty-four units ABOVE the feet, and the calf floats two thirds of a block in the air. */
    public static final float CALF=.55F;

    @Override protected void scale(ReindeerRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(CALF,CALF,CALF);
    }
    @Override protected float getShadowRadius(ReindeerRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?CALF:1);
    }
}
