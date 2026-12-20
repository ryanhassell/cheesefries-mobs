package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Catfish;

/** SMALL FAUNA 2.9 (SF-28). Draws a catfish with the picked look ({@link CatfishModel}) in its one skin. The renderer copies
 *  the animal's render contract (its eased {@code settled}, its barbel sweep phase, the mode that says how hard they sweep, its
 *  {@code individual}) into a {@link CatfishRenderState} and nothing else; the pure part is {@link #fill}. Size is the entity's
 *  SCALE attribute, applied by the base renderer (0.8 to 1.2, and 2.0 to 2.6 for a giant): no scale of its own.
 *
 *  The S of a swim reads the base state's walk position and speed. A catfish moves at .03 to .12 blocks a tick, which the
 *  game's walk animation turns into a speed of .12 to .48, so {@link #AMPLITUDE_GAIN} lifts it to what the studio judged. */
public final class CatfishRenderer extends MobRenderer<Catfish,CatfishRenderState,CatfishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"catfish"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,
            "textures/entity/catfish/catfish.png");
    static final float SHADOW=.3F;
    /** The walk speed of the vanilla animation is distance times four; the catfish's slow roam needs three times that to show. */
    public static final float AMPLITUDE_GAIN=3F;

    public CatfishRenderer(EntityRendererProvider.Context context) {
        super(context,new CatfishModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** How hard the barbels sweep (0..1) from the rate the entity advances their phase: slow on the bed, quick on the night roam. */
    public static float sweepOf(float settled,boolean roaming) {
        return Math.clamp(Catfish.barbelRate(settled,roaming)/Catfish.barbelRate(0F,true),.2F,1F);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. {@code barbelRadians} is the entity's sweep
     *  phase in radians; the model counts whole sweeps. */
    public static void fill(CatfishRenderState state,float settled,float barbelRadians,boolean roaming,float individual) {
        state.settled=settled;
        state.barbels=barbelRadians/Mth.TWO_PI;
        state.sweep=sweepOf(settled,roaming);
        state.individual=individual;
    }

    @Override public Identifier getTextureLocation(CatfishRenderState state) {return TEXTURE;}
    @Override public CatfishRenderState createRenderState() {return new CatfishRenderState();}
    @Override protected void setupRotations(CatfishRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        if(!state.isInWater) {
            // Vanilla's fish out of water: a flop, then on the side.
            poseStack.rotateDegrees(Axis.YP,4.3F*Mth.sin(.6F*state.ageInTicks));
            poseStack.translate(.1F,.1F,-.1F);
            poseStack.rotateDegrees(Axis.ZP,90F);
        }
    }
    @Override public void extractRenderState(Catfish entity,CatfishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        var mode=entity.mode();
        fill(state,entity.settled(partialTicks),entity.barbels(partialTicks),mode==Catfish.Mode.ROAM||mode==Catfish.Mode.FLEE,
                entity.individual());
        state.flee=Mth.lerp(partialTicks,entity.fleeO,entity.flee);
        state.walkAnimationSpeed=Math.min(1F,state.walkAnimationSpeed*AMPLITUDE_GAIN);
    }
}
