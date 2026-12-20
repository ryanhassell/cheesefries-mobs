package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Sidewinder;
import org.realisticworldgen.fabric.fauna.SidewinderPose;

/** SMALL FAUNA 2.29 (SF2-35 look B r2, installed by SF3 install card SF2-59). Draws a sidewinder with the picked look
 *  ({@link SidewinderModel}) in the skin {@code textures/entity/sidewinder/sidewinder.png}. The renderer copies the animal's render
 *  contract into a {@link SidewinderRenderState} and does the two things the model cannot: it turns the whole drawing
 *  {@link SidewinderPose#BODY_ANGLE} degrees off the heading while the snake moves (the snake travels diagonally to the way its body
 *  points, as a real one does) and it LOWERS the drawing into the sand as it buries (no block changes; the sand is the block's top face
 *  hiding the sunk body, the head and horns held clear by the model's own buried curve). While it moves on the surface it lays J-shaped
 *  marks in the sand ({@link TrackDecals}) from its own client positions, one every {@link #TRACK_EVERY} ticks.
 *
 *  <p>COST: ten model parts a snake, drawn only inside the entity renderer's own distance and frustum rules; the pose is a handful of
 *  sines per joint on a reused scratch. */
public final class SidewinderRenderer extends MobRenderer<Sidewinder,SidewinderRenderState,SidewinderModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"sidewinder"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/sidewinder/sidewinder.png");
    /** One J-mark each this many ticks while it moves (2.29), and no closer than this many blocks to the last. */
    public static final int TRACK_EVERY=8;
    public static final double TRACK_MIN_DIST=.12;

    public SidewinderRenderer(EntityRendererProvider.Context context) {
        super(context,new SidewinderModel(context.bakeLayer(LAYER)),0F);
        shadowStrength=0;
    }

    /** The whole mapping from the animal's contract to the model's state, pure. {@code buriedDepth} is the entity's 0..BURIED_DEPTH. */
    public static void fill(SidewinderRenderState state,float wind,float swim,float buried,float coil,float rattle,float strike,int side,
                            float individual) {
        state.wind=wind;
        state.moving=Math.clamp(swim*1.5F,0F,1F);
        state.bury=Math.clamp(buried/Sidewinder.BURIED_DEPTH,0F,1F);
        state.coil=Math.clamp(coil,0F,1F);
        state.rattle=Math.clamp(rattle,0F,1F);
        state.strike=Math.clamp(strike,0F,1F);
        state.side=side<0?-1:1;
        state.individual=individual;
    }

    /** How far the drawing is lowered into the sand, in blocks: the body's full {@link SidewinderPose#SINK} at the full burial. */
    public static float sink(float bury) {return (float)(Math.clamp(bury,0F,1F)*SidewinderPose.SINK);}

    /** The turn of the drawing off the heading, degrees: {@link SidewinderPose#bodyAngle}, none while it rests. Pure. */
    public static float turn(SidewinderRenderState state) {return SidewinderPose.bodyAngle(state.moving,state.side);}

    @Override public Identifier getTextureLocation(SidewinderRenderState state) {return TEXTURE;}
    @Override public SidewinderRenderState createRenderState() {return new SidewinderRenderState();}

    @Override public void extractRenderState(Sidewinder snake,SidewinderRenderState state,float partialTicks) {
        super.extractRenderState(snake,state,partialTicks);
        // the phase runs 0..1 and wraps: ease it across the wrap
        float wind=Mth.lerp(partialTicks,snake.windO(),snake.wind()+(snake.wind()<snake.windO()?1F:0F));
        fill(state,wind,snake.swim(),snake.buried(),snake.coil(),snake.rattle(),snake.strike(),snake.side(),snake.individual());
        // J-marks: only while it is moving on the surface (a buried snake leaves none)
        if(state.moving>.3F&&state.bury<.15F&&snake.level() instanceof ClientLevel client) {
            TrackDecals.follow(client,snake.getId(),snake.getX(),snake.getY(),snake.getZ(),
                    snake.getYRot()+turn(state),TrackDecals.Kind.J_MARK,TRACK_MIN_DIST,TRACK_EVERY);
        }
    }

    /** The heading, then the body's own turn off it, then the sink (all before the model's flip, in world axes). */
    @Override protected void setupRotations(SidewinderRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        poseStack.translate(0F,-sink(state.bury),0F);
        poseStack.rotate(Axis.YP.rotationDegrees(turn(state)));
    }
}
