package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Pupfish;
import org.realisticworldgen.fabric.fauna.PupfishRules;

/** SMALL FAUNA 2.27 (SF2-58, program 3 install). Draws a desert pupfish with the picked look B ({@link PupfishModel}, user 2026-10-20: "Pupfish B")
 *  in one of two skins on one 32 x 16 layout: BLUE (the territorial warm-season male) and DULL (olive-brown, dark bars: females and males out of
 *  season). The renderer copies the animal's render contract ({@code skin}, {@code male}, {@code dart}, {@code pick}, plus the swim, the scatter
 *  and the individual) into a {@link PupfishRenderState} and nothing else; the pure part is {@link #fill}, so the mapping is tested without an
 *  entity. The tail's beat is the animal's own clock plus the distance it has swum, so a fish that speeds up beats faster without a jump. Out of
 *  water it lies on its side as a vanilla fish does.
 *
 *  <p>The skin never falls back to anything: both textures are read by {@link #texture}, and a missing skin is the game's own missing-texture
 *  checkerboard, never silently a vanilla fish. */
public final class PupfishRenderer extends MobRenderer<Pupfish,PupfishRenderState,PupfishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"desert_pupfish"),"main");
    static final float SHADOW=.08F;
    /** The beat's base speed (radians a tick) and what the distance swum adds. */
    static final float BEAT_BASE=.28F,BEAT_PER_STEP=1.6F;
    /** The nod has two nips in its {@link PupfishRules#PICK_LEN} ticks. */
    static final float NIPS=2F;

    /** The skin of a state: the blue male or the dull one. */
    public static Identifier texture(boolean blue) {return blue?PupfishModel.TEXTURE_BLUE:PupfishModel.TEXTURE_DULL;}

    public PupfishRenderer(EntityRendererProvider.Context context) {
        super(context,new PupfishModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. {@code pickProgress} is 0 to 1 through the nod (0 when none),
     *  {@code pick} the nod's depth; {@code step} is how far it has swum (the walk position). */
    public static void fill(PupfishRenderState state,boolean blue,float swim,float dartPhase,float pick,float pickProgress,float scatterPhase,
                            float individual,float ageInTicks,float step) {
        state.blue=blue;
        state.swim=swim;
        state.dart=dartPhase;
        state.pick=pick;
        state.peck=pick*(.5F-.5F*(float)Math.cos(pickProgress*NIPS*Math.PI*2));
        state.scatter=scatterPhase;
        state.individual=individual;
        state.beat=ageInTicks*BEAT_BASE+step*BEAT_PER_STEP;
    }

    @Override public Identifier getTextureLocation(PupfishRenderState state) {return texture(state.blue);}
    @Override public PupfishRenderState createRenderState() {return new PupfishRenderState();}
    @Override public void extractRenderState(Pupfish entity,PupfishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        // a scattering fish swims flat out whatever its speed reads
        float swim=Math.max(entity.swim(),entity.flee());
        fill(state,entity.skin()==PupfishRules.Skin.BLUE,swim,Math.max(entity.dartPhase(partialTicks),0F),entity.pick(partialTicks),
                entity.pickProgress(partialTicks),entity.scatterPhase(partialTicks),MobAnimations.individual(entity.getUUID()),
                state.ageInTicks,state.walkAnimationPos);
    }
    @Override protected void setupRotations(PupfishRenderState state,PoseStack pose,float bodyRot,float scale) {
        super.setupRotations(state,pose,bodyRot,scale);
        if(!state.isInWater) {
            pose.translate(.1F,.1F,-.1F);
            pose.rotateDegrees(Axis.ZP,90F);
        }
    }

    /** The one line the pupfish's slot in {@link FaunaTwoClient} calls: the model layer and the renderer. */
    public static void register(EntityType<Pupfish> type) {
        ModelLayerRegistry.registerModelLayer(LAYER,PupfishModel::createBodyLayer);
        // A constructor reference can be the same object on every call. Each registry entry needs its own provider.
        EntityRenderers.register(ENTITY_RENDERER,type,new EntityRendererProvider<Pupfish>() {
            @Override public PupfishRenderer create(EntityRendererProvider.Context context) {
                return new PupfishRenderer(context);
            }
        });
    }
}
