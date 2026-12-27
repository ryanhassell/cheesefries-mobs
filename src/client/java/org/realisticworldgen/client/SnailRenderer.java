package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import org.joml.Quaternionf;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Snail;

/** SMALL FAUNA 2.7 (SF2-51). The ONE renderer of both snails: {@link SnailModel}, the picked look A, one of four skins. The contract it
 *  draws from is the design's: {@code withdrawn} (into the shell), {@code inverted} (flipped, hanging from the surface film), {@code glide}
 *  (the foot ripple), {@code variant}; the entity eases {@code withdrawn} and {@code inverted} on the client ({@code shut}, {@code flip}),
 *  so the stalks go in first and the shell drops over the foot. A garden snail that is out of its shell lays the glistening line
 *  ({@link TrackDecals}, two quads a block) from its own client positions.
 *
 *  <p>COST: four parts a snail, drawn only inside the entity renderer's own distance and frustum rules; the server keeps the number of snails
 *  to the crawler pool. No fallback texture: a variant always has its skin file, and the test {@code SnailModelTests} checks that every
 *  file exists. */
public final class SnailRenderer extends EntityRenderer<Snail,SnailRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"snail"),"main");
    /** Garden brown, garden pale, pond lymnaea, pond ramshorn: the order of {@link SnailPose#VARIANTS}. */
    public static final String[] SKINS={"garden_brown","garden_pale","pond_lymnaea","pond_ramshorn"};
    private static final Identifier[] TEXTURES=new Identifier[SKINS.length];
    static {
        for(int i=0;i<SKINS.length;i++)
            TEXTURES[i]=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/snail/"+SKINS[i]+".png");
    }
    private static boolean layerRegistered;

    private final SnailModel model;

    public SnailRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=0;shadowStrength=0;
        model=new SnailModel(context.bakeLayer(LAYER));
    }

    /** The index of a snail's look: the garden kinds are 0 and 1, the pond kinds 2 and 3 (variant is 0 or 1). Pure. */
    public static int variantIndex(boolean garden,int variant) {return (garden?0:2)+(variant&1);}
    /** The skin of a variant index (a test checks that its file exists). */
    public static Identifier texture(int variantIndex) {return TEXTURES[variantIndex];}

    /** Registers the one renderer for a snail type (and, once, the model layer both types share). */
    public static <T extends Snail> void register(EntityType<T> type) {
        if(!layerRegistered) {
            ModelLayerRegistry.registerModelLayer(LAYER,SnailModel::createBodyLayer);
            layerRegistered=true;
        }
        // A constructor reference can be the same object on every call. Each registry entry needs its own provider.
        EntityRenderers.register(ENTITY_RENDERER,type,new EntityRendererProvider<Snail>() {
            @Override public SnailRenderer create(EntityRendererProvider.Context context) {
                return new SnailRenderer(context);
            }
        });
    }

    @Override public SnailRenderState createRenderState() {return new SnailRenderState();}

    @Override public void extractRenderState(Snail snail,SnailRenderState state,float partialTicks) {
        super.extractRenderState(snail,state,partialTicks);
        state.variant=variantIndex(snail.garden(),snail.variant());
        state.withdrawn=Mth.lerp(partialTicks,snail.shutO,snail.shut);
        state.inverted=Mth.lerp(partialTicks,snail.flipO,snail.flip);
        state.surface=snail.getBbHeight()*16F;
        state.glide=snail.glide();
        state.speed=Math.clamp((float)Math.hypot(snail.getX()-snail.xo,snail.getZ()-snail.zo)*160F,0F,1F);
        state.individual=MobAnimations.individual(snail.getUUID());
        state.yaw=Mth.rotLerp(partialTicks,snail.yRotO,snail.getYRot());
        if(snail.leavesGlisten()&&snail.level() instanceof ClientLevel client) {
            // Two quads a block (the mark is half a block across), none more often than every 10 ticks.
            TrackDecals.follow(client,snail.getId(),snail.getX(),snail.getY(),snail.getZ(),snail.getYRot(),TrackDecals.Kind.GLISTEN,.5,10);
        }
    }

    /** The turn that puts the model's front (its -z, the way every model in the game faces) on the crawler's heading
     *  {@code (-sin yaw, cos yaw)}: the same turn a living entity gets. Pure. */
    public static Quaternionf headingRotation(float yawDegrees) {return new Quaternionf().rotationY((float)Math.toRadians(180F-yawDegrees));}

    @Override public void submit(SnailRenderState state,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
        if(state.isInvisible) return;
        pose.pushPose();
        pose.rotate(headingRotation(state.yaw));
        // The models are authored y down from the floor, as a living entity's are: the same flip and lift LivingEntityRenderer gives them.
        pose.scale(-1F,-1F,1F);
        pose.translate(0F,-1.501F,0F);
        collector.submitModel(model,state,pose,MorphTextures.skin(state,TEXTURES[state.variant]),state.lightCoords,OverlayTexture.NO_OVERLAY,state.outlineColor);
        pose.popPose();
    }
}
