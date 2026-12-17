package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Sturgeon;

/** MORE FAUNA MF-I17. Draws a sturgeon with the picked look ({@link SturgeonModel}) in its one skin. The renderer copies the animal's
 *  render contract (design/more-fauna/sturgeon.md 9: the state, the eased settle, roll and breach, the SCALE attribute, the
 *  {@code individual} from the UUID) into a {@link SturgeonRenderState} and nothing else; the pure part is {@link #fill}. Size is the
 *  entity's SCALE attribute, applied by the base renderer (.75 to 1.15, and 1.6 to 2.0 for an old one): no scale of its own, no second skin.
 *
 *  The S of a swim reads the base state's walk position and speed. A sturgeon cruises at a few hundredths of a block a tick, which the game's
 *  walk animation turns into a small speed, so {@link #AMPLITUDE_GAIN} lifts it to what the studio judged (the catfish's way). */
public final class SturgeonRenderer extends MobRenderer<Sturgeon,SturgeonRenderState,SturgeonModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"sturgeon"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,
            "textures/entity/sturgeon/sturgeon.png");
    static final float SHADOW=.35F;
    public static final float AMPLITUDE_GAIN=3F;

    public SturgeonRenderer(EntityRendererProvider.Context context) {
        super(context,new SturgeonModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(SturgeonRenderState state,Sturgeon.State mode,float settled,float roll,float breach,float scale,float individual) {
        state.state=mode;
        state.settled=settled;
        state.roll=roll;
        state.breach=breach;
        state.scale=scale;
        state.individual=individual;
    }

    @Override public Identifier getTextureLocation(SturgeonRenderState state) {return TEXTURE;}
    @Override public SturgeonRenderState createRenderState() {return new SturgeonRenderState();}
    @Override protected void setupRotations(SturgeonRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        // Vanilla's fish out of water: a flop, then on the side. Only FLOP: a breach is out of the water too, and is drawn upright.
        if(state.state==Sturgeon.State.FLOP) {
            poseStack.rotateDegrees(Axis.YP,4.3F*Mth.sin(.6F*state.ageInTicks));
            poseStack.translate(.1F,.1F,-.1F);
            poseStack.rotateDegrees(Axis.ZP,90F);
        }
    }
    @Override public void extractRenderState(Sturgeon entity,SturgeonRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.state(),entity.settled(partialTicks),entity.roll(partialTicks),entity.breach(partialTicks),entity.scale(),
                entity.individual());
        state.walkAnimationSpeed=Math.min(1F,state.walkAnimationSpeed*AMPLITUDE_GAIN);
    }
}
