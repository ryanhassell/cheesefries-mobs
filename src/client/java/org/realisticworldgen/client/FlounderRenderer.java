package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Flounder;
import org.realisticworldgen.fabric.fauna.BucketFishSize;

/** SMALL FAUNA SF-4 look A, installed by SF-29. Draws a flounder with {@link FlounderModel} in its one skin
 *  ({@code textures/entity/flounder/flounder.png}, 64 x 32). The entity has no colour variants ({@code variant()} is 0).
 *
 *  The renderer copies the animal's render contract (the eased public floats of {@link Flounder}) into a
 *  {@link FlounderRenderState} and nothing else; the pure part is {@link #fill}, so the mapping is tested without an entity.
 *  Size is the animal's own: 1.0 times an individual factor of .92 to 1.08, shadow .3 (a flat oval on the bed). */
public final class FlounderRenderer extends MobRenderer<Flounder,FlounderRenderState,FlounderModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"flounder"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/flounder/flounder.png");
    static final float SHADOW=.3F;

    public FlounderRenderer(EntityRendererProvider.Context context) {
        super(context,new FlounderModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The individual spread: .92 for the smallest to 1.08 for the largest. */
    public static float scaleOf(float individual) {return .92F+.16F*individual;}

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(FlounderRenderState state,float settled,float buried,float ripple,float glide,float flee,float strike,
                            boolean inWater,float individual) {
        state.settled=settled;state.buried=buried;state.ripple=ripple;state.glide=glide;state.flee=flee;state.strike=strike;
        state.inWater=inWater;state.individual=individual;
    }

    @Override public Identifier getTextureLocation(FlounderRenderState state) {return TEXTURE;}
    @Override public FlounderRenderState createRenderState() {return new FlounderRenderState();}
    @Override protected void scale(FlounderRenderState state,PoseStack poseStack) {
        float s=scaleOf(state.bucketSizeSample>=0?state.bucketSizeSample:state.individual);
        poseStack.scale(s,s,s);
    }
    @Override public void extractRenderState(Flounder entity,FlounderRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.bucketSizeSample=BucketFishSize.captured(entity);
        fill(state,entity.settled(partialTicks),entity.buried(partialTicks),entity.ripple(partialTicks),
                Mth.lerp(partialTicks,entity.swimO,entity.swim),Mth.lerp(partialTicks,entity.fleeO,entity.flee),
                entity.strike(partialTicks),entity.inWater(),entity.individual());
        state.dive=entity.dive(partialTicks);
    }
}
