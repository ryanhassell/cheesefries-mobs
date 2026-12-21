package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Fennec;
import org.realisticworldgen.fabric.fauna.FennecContent;

/** SMALL FAUNA 2.28 (SF2-34 look C r4, installed by SF3 install card SF2-59). Draws a fennec with the picked look ({@link FennecModel}) in
 *  the skin {@code textures/entity/fennec_fox/fennec_fox.png}. The fennec IS a vanilla {@code Fox} (sleeping, crouching, pouncing and the
 *  AI are vanilla's); only the drawing is ours. The renderer turns the fox's flags and the three extras of the render contract
 *  ({@link Fennec#ears}, {@link Fennec#dig}, {@link Fennec#atDen}) into the 0..1 amounts the model blends by, in the pure
 *  {@link #fill}:
 *  <ul>
 *  <li>sit and sleep are the fox's flags; dig is the synced 0..1 (and a faceplant, the head in the ground after a pounce, reads as a
 *      part dig); listen is the synced ear swivel;</li>
 *  <li>the POUNCE has no timeline in vanilla, so its phase is read off the body: crouching maps the crouch amount onto the first
 *      third (rump up), the flight maps the vertical speed onto the spring, flight and nose-first dive ({@link #pouncePhase}), and
 *      the landing is the last of it;</li>
 *  <li>a fennec moving faster than {@link #TROT_SPEED} trots (diagonal pairs) instead of walking;</li>
 *  <li>asleep at the den it is sunk {@link Fennec#SINK} into the sand (the drawing is lowered; no block changes).</li>
 *  </ul>
 *  A baby is drawn at {@link #BABY_SCALE}. Scale 1.0 otherwise (the hitbox is .45 x .5), shadow .25. */
public final class FennecRenderer extends MobRenderer<Fennec,FennecRenderState,FennecModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"fennec"),"main");
    /** GOLD PASS (2026-11-10): the remodel wears the typed 128 x 128 skins; a kit has its own (lowest contrast). The old 64 x 32 skin is
     *  kept in the harness (art/gold-pass/fennec/old/). */
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/fennec_fox/fennec_fox.png"),
            KIT_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/fennec_fox/fennec_fox_kit.png");
    public static final float SHADOW=.25F,BABY_SCALE=.55F;
    /** The walk animation speed (0..1) above which it trots. */
    public static final float TROT_SPEED=.8F;

    public FennecRenderer(EntityRendererProvider.Context context) {
        super(context,new FennecModel(context.bakeLayer(LAYER)),SHADOW);
        addLayer(new RenderLayer<>(this) {
            @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,FennecRenderState state,
                                         float yaw,float pitch) {
                if(state.heldItem.isEmpty()) return;
                pose.pushPose();
                getParentModel().translateToMouth(pose);
                pose.rotateDegrees(Axis.XP,90F);
                // Cancel the two-pixel lift in a generated item's GROUND transform at the bite point.
                pose.translate(0F,-2F/16F,0F);
                state.heldItem.submit(pose,collector,light,OverlayTexture.NO_OVERLAY,state.outlineColor);
                pose.popPose();
            }
        });
    }

    /** How far through the pounce a fennec is, 0..1, read off the body: {@code .3} at the end of the crouch (the rump up), {@code .42}
     *  as it leaves the ground rising, {@code .92} falling in the dive, and {@code .94} for the landing. Pure. */
    public static float pouncePhase(boolean crouching,float crouchAmount,boolean pouncing,boolean onGround,double verticalSpeed) {
        if(pouncing&&!onGround) return .42F+.5F*Math.clamp((float)(.55-verticalSpeed)/1.1F,0F,1F);
        if(pouncing) return .94F;
        if(crouching) return .30F*Math.clamp(crouchAmount,0F,1F);
        return 0F;
    }
    /** How much of a pounce it is in, 0..1: the crouch grows into it, the flight is all of it. Pure. */
    public static float pounceAmount(boolean crouching,float crouchAmount,boolean pouncing) {
        return pouncing?1F:crouching?Math.clamp(crouchAmount,0F,1F):0F;
    }

    /** The whole mapping from the fox's flags and the contract to the model's state, pure. */
    public static void fill(FennecRenderState state,boolean sitting,boolean sleeping,boolean crouching,float crouchAmount,boolean pouncing,
                            boolean faceplanted,boolean onGround,double verticalSpeed,float dig,float ears,boolean atDen,float individual) {
        state.sit=sitting&&!sleeping?1F:0F;
        state.sleep=sleeping?1F:0F;
        state.dig=Math.clamp(Math.max(dig,faceplanted?.6F:0F),0F,1F);
        state.pounce=pounceAmount(crouching,crouchAmount,pouncing);
        state.phase=pouncePhase(crouching,crouchAmount,pouncing,onGround,verticalSpeed);
        state.listen=atDen?0F:Math.clamp(ears,0F,1F);
        state.denLeft=state.denRight=0;
        state.fast=state.walkAnimationSpeed>TROT_SPEED?1F:0F;
        state.atDen=atDen;
        state.individual=individual;
    }

    /** The render offset: 0, or -{@link Fennec#SINK} blocks while asleep at the den. */
    public static float sinkFor(boolean atDen) {return atDen?(float)-Fennec.SINK:0F;}

    /** Which skin: pure, so a test can read it. */
    public static final class Pick {
        public Identifier of(boolean baby) {return baby?KIT_TEXTURE:TEXTURE;}
    }
    @Override public Identifier getTextureLocation(FennecRenderState state) {return new Pick().of(state.isBaby);}
    @Override public FennecRenderState createRenderState() {return new FennecRenderState();}
    @Override public void extractRenderState(Fennec fennec,FennecRenderState state,float partialTicks) {
        super.extractRenderState(fennec,state,partialTicks);
        HoldingEntityRenderState.extractHoldingEntityRenderState(fennec,state,itemModelResolver);
        fill(state,fennec.isSitting(),fennec.isSleeping(),fennec.isCrouching(),fennec.getCrouchAmount(partialTicks),fennec.isPouncing(),
                fennec.isFaceplanted(),fennec.onGround(),fennec.getDeltaMovement().y,fennec.dig(),fennec.ears(),fennec.atDen(),
                fennec.individual());
        if(state.atDen) {
            state.denLeft=fennec.denLeft(partialTicks);
            state.denRight=fennec.denRight(partialTicks);
        }
    }
    /** Lowered into the sand at the den, in world axes (before the model's flip). */
    @Override protected void setupRotations(FennecRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        poseStack.translate(0F,sinkFor(state.atDen),0F);
    }
    // Include the full ears, tail and sunk sleeping pose independently of the collision bounds.
    static final double HIT_W=.45,HIT_H=.5,DRAWN_TOP=1.55,DRAWN_REACH=.96,DRAWN_BELOW=-.35;
    /** The culling box, pure: the drawn fennec in its tallest, widest and lowest pose; the gameplay hitbox is unchanged. {@code x,y,z} is the
     *  entity's position (its feet). */
    public static AABB cullingBox(double x,double y,double z) {
        return new AABB(x-DRAWN_REACH,y+DRAWN_BELOW,z-DRAWN_REACH,x+DRAWN_REACH,y+Math.max(HIT_H,DRAWN_TOP),z+DRAWN_REACH);
    }
    @Override protected AABB getBoundingBoxForCulling(Fennec fennec,float partialTicks) {
        return cullingBox(fennec.getX(),fennec.getY(),fennec.getZ()).minmax(super.getBoundingBoxForCulling(fennec,partialTicks));
    }

    @Override protected void scale(FennecRenderState state,PoseStack poseStack) {
        if(state.isBaby) poseStack.scale(BABY_SCALE,BABY_SCALE,BABY_SCALE);
    }

    /** The one line the {@code fennec} slot of {@link FaunaTwoClient} calls. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,FennecModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,FennecContent.FENNEC,FennecRenderer::new);
    }
}
