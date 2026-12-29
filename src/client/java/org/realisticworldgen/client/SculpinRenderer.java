package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Sculpin;
import org.realisticworldgen.fabric.fauna.BucketFishSize;
import org.realisticworldgen.fabric.fauna.SculpinRules;

/** SMALL FAUNA 2.13 (SF-25). Draws the sculpin with the picked look B, the bullhead ({@link SculpinModel}, eight parts) in
 *  {@code textures/entity/sculpin/sculpin.png}. The renderer copies the animal's render contract ({@code hop(partial)},
 *  {@code fins(partial)}) into a {@link SculpinRenderState}, with two things the model's three states ask for that the entity does
 *  not send as such:
 *  <ul>
 *  <li><b>settle.</b> After a landing the pectoral fans are still easing back out to flat ({@code fins} below 1 with no hop): that
 *      ease IS the settle, so the model's settle phase is the fan spread itself (never exactly 0, which would read as the still pose).</li>
 *  <li><b>flee.</b> A dart away runs {@link SculpinRules#FLEE_FOR} ticks, long past one hop, and the hop counter then reads 1 for
 *      most of it. The model draws a flight as a run of hops: the phase repeats every {@link SculpinRules#HOP_TICKS} ticks.</li>
 *  </ul>
 *  Size is one scale of .92 to 1.08 by the individual. */
public final class SculpinRenderer extends MobRenderer<Sculpin,SculpinRenderState,SculpinModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"sculpin"),"main");
    public static final Identifier SKIN=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/sculpin/sculpin.png");
    static final float SHADOW=.15F;

    public SculpinRenderer(EntityRendererProvider.Context context) {
        super(context,new SculpinModel(context.bakeLayer(LAYER)),SHADOW);
    }

    public static float scaleOf(float individual) {return .92F+.16F*individual;}

    /** The hop phase the model takes: a flight repeats the hop; otherwise the entity's own. {@code hopTicks} counts 1.. through a hop or a flight. */
    public static float hopPhase(float hop,int hopTicks,boolean fleeing,float partial) {
        if(fleeing&&hopTicks>0) return ((hopTicks-1+partial)%SculpinRules.HOP_TICKS)/SculpinRules.HOP_TICKS;
        return hop;
    }
    /** The settle phase: the fans easing back to flat after the body has come to rest. */
    public static float settleOf(float hop,float fins,boolean fleeing) {
        if(fleeing||hop>0F||fins>=.999F) return 0F;
        return Math.max(.001F,fins);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(SculpinRenderState s,float hop,int hopTicks,float fins,float flee,float partial,float individual) {
        boolean fleeing=flee>.5F;
        s.hop=hopPhase(hop,hopTicks,fleeing,partial);
        s.settle=settleOf(s.hop,fins,fleeing);
        s.fins=fins;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(SculpinRenderState state) {return SKIN;}
    @Override public SculpinRenderState createRenderState() {return new SculpinRenderState();}
    @Override protected void scale(SculpinRenderState state,PoseStack poseStack) {
        float s=scaleOf(state.bucketSizeSample>=0?state.bucketSizeSample:state.individual);
        poseStack.scale(s,s,s);
    }
    @Override protected void setupRotations(SculpinRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        FishFlop.apply(state.isInWater,state.ageInTicks,poseStack,scale);
    }
    @Override public void extractRenderState(Sculpin entity,SculpinRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.bucketSizeSample=BucketFishSize.captured(entity);
        fill(state,entity.hop(partialTicks),entity.hopTicks(),entity.fins(partialTicks),entity.flee(),partialTicks,entity.individual());
    }
}
