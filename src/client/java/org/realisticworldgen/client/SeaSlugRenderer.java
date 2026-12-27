package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.SeaSlug;

/** SMALL FAUNA 2.22 (SF2-56). Draws a sea slug with the picked look B ({@link SeaSlugModel}) in one of four skins,
 *  {@code textures/entity/sea_slug/<kind>.png} (32 x 32). A sea slug is a non-living crawler, so this is a plain
 *  {@link EntityRenderer} that sets the model up the way a living renderer does (turned by the heading, mirrored, set on the
 *  ground) and submits it. The renderer copies the animal's render contract into a {@link SeaSlugRenderState} and nothing else; the
 *  pure part is {@link #fill}. COST: eight parts a slug, drawn inside the entity renderer's own distance and frustum rules; the
 *  server keeps the number of sea slugs to the crawler pool. No fallback texture: every kind has its file (a test checks it). */
public final class SeaSlugRenderer extends EntityRenderer<SeaSlug,SeaSlugRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"sea_slug"),"main");
    /** The slug creeps about .003 of a block a tick; this much a tick is a full glide. */
    static final float FULL_GLIDE=.002F;

    private final SeaSlugModel model;

    public SeaSlugRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=0;shadowStrength=0;
        model=new SeaSlugModel(context.bakeLayer(LAYER));
    }

    /** Registers the layer and the renderer for the sea slug type. */
    public static <T extends SeaSlug> void register(EntityType<T> type) {
        ModelLayerRegistry.registerModelLayer(LAYER,SeaSlugModel::createBodyLayer);
        // A constructor reference can be the same object on every call. Each registry entry needs its own provider.
        EntityRenderers.register(ENTITY_RENDERER,type,new EntityRendererProvider<SeaSlug>() {
            @Override public SeaSlugRenderer create(EntityRendererProvider.Context context) {
                return new SeaSlugRenderer(context);
            }
        });
    }

    /** The skin of a variant (the entity's {@code variant()}). */
    public static Identifier texture(int variant) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,
                "textures/entity/sea_slug/"+SeaSlugModel.KINDS[Math.floorMod(variant,SeaSlugModel.KINDS.length)]+".png");
    }

    /** The whole mapping from the animal's contract to the model's state, pure. {@code speed} is the blocks it moved last tick. */
    public static void fill(SeaSlugRenderState state,int variant,float yaw,float individual,float glidePhase,float speed,float withdraw) {
        state.variant=variant;state.yaw=yaw;state.individual=individual;
        state.glide=Math.clamp(speed/FULL_GLIDE,0F,1F);
        state.wave=glidePhase*Mth.TWO_PI;
        state.withdraw=withdraw;
        state.graze=0;
        state.holdfast=0;
        // the cerata always sway a little, and harder while it creeps
        state.sway=.5F+.5F*state.glide;
    }

    @Override public SeaSlugRenderState createRenderState() {return new SeaSlugRenderState();}

    @Override public void extractRenderState(SeaSlug slug,SeaSlugRenderState state,float partialTicks) {
        super.extractRenderState(slug,state,partialTicks);
        fill(state,slug.variant(),Mth.rotLerp(partialTicks,slug.yRotO,slug.getYRot()),MobAnimations.individual(slug.getUUID()),slug.glide(),
                (float)Math.hypot(slug.getX()-slug.xo,slug.getZ()-slug.zo),Mth.lerp(partialTicks,slug.withdrawAmtO,slug.withdrawAmt));
        state.graze=slug.grazeTime(partialTicks);
        state.holdfast=slug.holdfastTurn(partialTicks);
    }

    @Override public void submit(SeaSlugRenderState state,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
        if(state.isInvisible) return;
        pose.pushPose();
        // as a living renderer: the heading (the crawler's is (-sin yaw, cos yaw)), then the model's own mirror, set on the ground
        pose.rotateDegrees(Axis.YP,180F-state.yaw);
        pose.scale(-1F,-1F,1F);
        pose.translate(0F,-1.501F,0F);
        collector.submitModel(model,state,pose,model.renderType(MorphTextures.skin(state,texture(state.variant))),state.lightCoords,OverlayTexture.NO_OVERLAY,state.outlineColor);
        pose.popPose();
    }
}
