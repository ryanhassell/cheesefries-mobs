package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.MuskOx;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R298. Draws a musk ox with its model ({@link MuskOxModel}) and its authored skin.
 *
 *  A plain {@link MobRenderer} with the calf's scale applied in {@link #scale}, not an ageable renderer with a second
 *  baked layer -- see {@link #CALF}. The ring only means something if the calves inside it are visibly calves. */
public final class MuskOxRenderer extends MobRenderer<MuskOx,MuskOxRenderState,MuskOxModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"musk_ox"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/musk_ox.png");

    public MuskOxRenderer(EntityRendererProvider.Context context) {
        super(context,new MuskOxModel(context.bakeLayer(LAYER)),.95F);
    }
    @Override public Identifier getTextureLocation(MuskOxRenderState state) {return TEXTURE;}
    @Override public MuskOxRenderState createRenderState() {return new MuskOxRenderState();}
    @Override public void extractRenderState(MuskOx entity,MuskOxRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        // The ring and the graze are eased on the entity, on the client, so the head comes down over a second rather
        // than snapping down on the tick the server changed its mind.
        state.ring=Mth.lerp(partialTicks,entity.ringO,entity.ring);
        state.graze=Mth.lerp(partialTicks,entity.grazeO,entity.graze);
        state.charge=entity.charging()?1:0;
        state.individual=MobAnimations.individual(entity.getUUID());
    }

    /** How big a calf is drawn beside a grown one. The scale is applied HERE rather than through a second baked layer,
     *  and that matters: at this point in the render the pose stack's origin is the animal's own feet, so scaling about
     *  it leaves the calf standing on the ground. A mesh scaled at bake time is scaled about the model origin, which is
     *  twenty-four units ABOVE the feet, and the calf floats two thirds of a block in the air. */
    public static final float CALF=.55F;

    @Override protected void scale(MuskOxRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(CALF,CALF,CALF);
    }
    @Override protected float getShadowRadius(MuskOxRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?CALF:1);
    }
}
