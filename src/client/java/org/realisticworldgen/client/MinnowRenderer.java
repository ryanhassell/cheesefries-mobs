package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Minnow;
import org.realisticworldgen.fabric.fauna.BucketFishSize;

/** SMALL FAUNA 2.5 (SF-25). Draws the minnow with the picked look A ({@link MinnowModel}, five parts) in
 *  {@code textures/entity/minnow/minnow.png}, and in {@code minnow_flash.png} (the silver rows near white) while the fish is
 *  rolled onto its flank in a school turn: the flash a school gives when it turns is a SKIN swap, not a model change.
 *
 *  The renderer copies the animal's render contract (the eased public floats of {@link Minnow} and its getters) into a
 *  {@link MinnowRenderState} and nothing else; the pure part is {@link #fill}, so the mapping is tested without an entity.
 *  The entity does not send a roll: a fish in a TIGHT school (its {@code school()}) that is yawing fast is turning with the
 *  school, so its roll follows its yaw rate (see {@link #rollOf}). Size is one scale of .92 to 1.08 by the individual. */
public final class MinnowRenderer extends MobRenderer<Minnow,MinnowRenderState,MinnowModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"minnow"),"main");
    public static final Identifier SKIN=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/minnow/minnow.png");
    public static final Identifier FLASH=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/minnow/minnow_flash.png");
    static final float SHADOW=.1F;
    /** Radians of roll per degree a tick of yaw rate, and the most a fish rolls. */
    static final float ROLL_PER_DEGREE=.05F,MAX_ROLL=.85F;
    /** Beat radians per unit of the walk animation's position, and per tick of idle sway. */
    static final float BEAT_PER_STEP=2F,BEAT_PER_TICK=.2F;

    public MinnowRenderer(EntityRendererProvider.Context context) {
        super(context,new MinnowModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The individual spread of size. */
    public static float scaleOf(float individual) {return .92F+.16F*individual;}
    /** The roll of a fish turning with its school: its yaw rate in degrees a tick, scaled by how tight the school is (0..1). */
    public static float rollOf(float yawRate,float school) {
        return Math.clamp(yawRate*ROLL_PER_DEGREE,-MAX_ROLL,MAX_ROLL)*Math.clamp(school,0F,1F);
    }
    /** The scatter phase the model takes: the C-start's progress, 0 once it is over (the dash that follows is an ordinary beat). */
    public static float scatterOf(float burst) {return burst>=1F?0F:Math.max(0F,burst);}

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(MinnowRenderState s,float walkPos,float swim,float burst,float yawRate,float school,float individual) {
        s.beat=walkPos*BEAT_PER_STEP+s.ageInTicks*BEAT_PER_TICK;
        s.swim=Math.clamp(swim,0F,1F);
        s.scatter=scatterOf(burst);
        s.roll=rollOf(yawRate,school);
        s.turn=0F;
        s.individual=individual;
    }

    /** The skin of the frame: the flash skin once the fish is rolled past the threshold. */
    public static Identifier skinOf(MinnowRenderState state) {return state.flashing()?FLASH:SKIN;}
    @Override public Identifier getTextureLocation(MinnowRenderState state) {return skinOf(state);}
    @Override public MinnowRenderState createRenderState() {return new MinnowRenderState();}
    @Override protected void scale(MinnowRenderState state,PoseStack poseStack) {
        float s=scaleOf(state.bucketSizeSample>=0?state.bucketSizeSample:state.individual);
        poseStack.scale(s,s,s);
    }
    @Override protected void setupRotations(MinnowRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        FishFlop.apply(state.isInWater,state.ageInTicks,poseStack,scale);
    }
    @Override public void extractRenderState(Minnow entity,MinnowRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.bucketSizeSample=BucketFishSize.captured(entity);
        fill(state,state.walkAnimationPos,entity.swim(),Mth.lerp(partialTicks,entity.burstO,entity.burst),
                Mth.wrapDegrees(entity.yBodyRot-entity.yBodyRotO),entity.school(),entity.individual());
    }
}
