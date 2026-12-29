package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BrookTrout;
import org.realisticworldgen.fabric.fauna.BucketFishSize;

/** SMALL FAUNA 2.6 (SF-25). Draws the brook trout with the picked look A ({@link BrookTroutModel}, seven parts) in
 *  {@code textures/entity/brook_trout/brook_trout.png}. The renderer copies the animal's render contract (the eased public
 *  floats of {@link BrookTrout}: hold, leap, dart, rise, and {@code flee()}) into a {@link BrookTroutRenderState}; the speed over
 *  the ground and the vertical speed come from the entity's motion. The pure part is {@link #fill}. Size is one scale of .94 to
 *  1.08 by the individual. */
public final class BrookTroutRenderer extends MobRenderer<BrookTrout,BrookTroutRenderState,BrookTroutModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"brook_trout"),"main");
    public static final Identifier SKIN=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/brook_trout/brook_trout.png");
    static final float SHADOW=.2F;
    static final float BEAT_PER_STEP=1.9F,BEAT_PER_TICK=.14F;

    public BrookTroutRenderer(EntityRendererProvider.Context context) {
        super(context,new BrookTroutModel(context.bakeLayer(LAYER)),SHADOW);
    }

    public static float scaleOf(float individual) {return .94F+.14F*individual;}

    /** The whole mapping from the animal's contract to the model's state, pure. {@code dartDelta} is how much {@code dart} rose over the last tick. */
    public static void fill(BrookTroutRenderState s,float walkPos,float speed,float flee,float hold,float leap,float dart,float dartDelta,
                            float rise,float climb,float individual) {
        s.beat=walkPos*BEAT_PER_STEP+s.ageInTicks*BEAT_PER_TICK*(1F+2F*Math.clamp(dart,0F,1F));
        s.swim=Math.clamp(speed/.12F,0F,1F);
        s.flee=Math.clamp(flee,0F,1F);
        s.hold=hold;s.leap=leap;s.dart=dart;s.rise=rise;
        s.dartRise=Math.clamp(dartDelta*4F,0F,1F);
        s.climb=climb;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(BrookTroutRenderState state) {return SKIN;}
    @Override public BrookTroutRenderState createRenderState() {return new BrookTroutRenderState();}
    @Override protected void scale(BrookTroutRenderState state,PoseStack poseStack) {
        float s=scaleOf(state.bucketSizeSample>=0?state.bucketSizeSample:state.individual);
        poseStack.scale(s,s,s);
    }
    @Override protected void setupRotations(BrookTroutRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        applyFlop(state,poseStack,scale);
    }

    static void applyFlop(BrookTroutRenderState state,PoseStack poseStack,float scale) {
        // The airborne leap already has a nose/tail arc. Only a stranded fish rolls onto its side.
        if(state.leap<=0) FishFlop.apply(state.isInWater,state.ageInTicks,poseStack,scale);
    }
    @Override public void extractRenderState(BrookTrout entity,BrookTroutRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.bucketSizeSample=BucketFishSize.captured(entity);
        var move=entity.getDeltaMovement();
        fill(state,state.walkAnimationPos,(float)move.horizontalDistance(),entity.flee(),
                Mth.lerp(partialTicks,entity.holdO,entity.hold),Mth.lerp(partialTicks,entity.leapO,entity.leap),
                Mth.lerp(partialTicks,entity.dartO,entity.dart),entity.dart-entity.dartO,
                Mth.lerp(partialTicks,entity.riseO,entity.rise),climb(entity.getY(),entity.yo),MobAnimations.individual(entity.getUUID()));
    }

    // Remote fish move by interpolation. Their last velocity packet can still point up during descent.
    static float climb(double y,double previousY) {
        return (float)Math.clamp(y-previousY,-.5,.5);
    }
}
