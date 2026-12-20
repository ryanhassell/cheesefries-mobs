package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;

/** SMALL FAUNA 2 (SF2-4). The TEMPORARY flock renderer (tinted cubes with flapping quads, {@link FlockModel}), one class for every flock
 *  species. Each species card registers its type with one line, {@code FlockRenderer.register(TYPE, tintArgb)}, and later replaces the
 *  model with its picked look. The renderer copies the entity's contract (mode, count, seed, patch, roost face) and how it is moving into
 *  a {@link FlockRenderState} and nothing else ({@link #fill}, pure). */
public final class FlockRenderer<T extends BirdFlock> extends MobRenderer<T,FlockRenderState,FlockModel> {
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/flock/flock.png");
    private final int tint;

    public FlockRenderer(EntityRendererProvider.Context context,int tint) {
        super(context,new FlockModel(context.bakeLayer(FlockModel.LAYER)),.3F);
        this.tint=tint;
    }
    /** The whole mapping from the entity's contract to the model's state, pure. {@code yawDegrees} is the flock's yaw; {@code turnDegrees}
     *  its change over the last tick. */
    public static void fill(FlockRenderState state,BirdFlock.Mode mode,int count,int seed,int patchSide,Direction face,float yawDegrees,
                            float turnDegrees,float speed) {
        state.mode=mode;state.count=count;state.seed=seed;state.patchSide=patchSide;state.face=face;
        float yaw=yawDegrees*Mth.DEG_TO_RAD;
        state.fx=-Mth.sin(yaw);state.fz=Mth.cos(yaw);
        state.speed=speed;
        state.turn=turnDegrees*Mth.DEG_TO_RAD;
    }
    @Override public Identifier getTextureLocation(FlockRenderState state) {return TEXTURE;}
    /** The members are placed in the world frame ({@link FlockDraw}), so the model is not turned by the entity's body yaw as well. */
    @Override protected void setupRotations(FlockRenderState state,com.mojang.blaze3d.vertex.PoseStack pose,float bodyRot,float scale) {
        super.setupRotations(state,pose,FlockDraw.bodyRot(bodyRot),scale);
    }
    @Override public FlockRenderState createRenderState() {return new FlockRenderState();}
    @Override protected int getModelTint(FlockRenderState state) {return tint;}
    @Override public void extractRenderState(T entity,FlockRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        float speed=(float)Math.hypot(entity.getX()-entity.xo,entity.getZ()-entity.zo);
        fill(state,entity.mode(),entity.count(),entity.seed(),entity.patchSide(),entity.roostFace(),entity.getYRot(),
                Mth.wrapDegrees(entity.getYRot()-entity.yRotO),speed);
    }

    /** The one line a species card adds in its slot of the client entry point. */
    public static <T extends BirdFlock> void register(EntityType<T> type,int tintArgb) {
        EntityRenderers.register(ENTITY_RENDERER,type,context->new FlockRenderer<T>(context,tintArgb));
    }
}
