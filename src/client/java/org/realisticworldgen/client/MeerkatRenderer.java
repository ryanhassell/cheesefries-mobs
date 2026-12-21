package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Meerkat;
import org.realisticworldgen.client.mob.Gait;

import java.util.Map;
import java.util.WeakHashMap;

/** MORE FAUNA MF-I8 (design/more-fauna/meerkat.md 9). Draws a meerkat with the picked look ({@link MeerkatModel}, gold pass remodel) in its typed
 *  skins: {@code textures/entity/meerkat/meerkat.png} for the adult and {@code meerkat_pup.png} for the pup, which has its own model
 *  (11 parts at scale .3, the render contract's {@code isBaby}). An {@link AgeableMobRenderer} for that reason.
 *
 *  <p>What it adds to the entity's contract ({@link MeerkatRenderState}): the client's WALK and RUN from the walk speed (the server
 *  decides every other state); the pose mix, eased over {@link #EASE_TICKS} ticks so SENTRY rises over 8 ticks instead of snapping
 *  ({@link MeerkatModel#POSE}); and the burrow: the whole drawing is lowered by {@code sink} times {@link MeerkatModel#SINK_UNITS}
 *  units (.6 of that for a pup), which the ground hides (nothing is dug, no block is written). */
public final class MeerkatRenderer extends AgeableMobRenderer<Meerkat,MeerkatRenderState,MeerkatModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"meerkat"),"main");
    public static final ModelLayerLocation PUP_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"meerkat"),"pup");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/meerkat/meerkat.png"),
            PUP_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/meerkat/meerkat_pup.png");
    public static final float SHADOW=.15F;
    /** The walk animation speed (0..1) above which it bolts. */
    public static final float RUN_SPEED=.6F;
    /** The rise to the stand takes 8 ticks (meerkat.md 10). */
    public static final int EASE_TICKS=8;

    private final Map<Meerkat,float[]> eased=new WeakHashMap<>();

    public MeerkatRenderer(EntityRendererProvider.Context context) {
        super(context,new MeerkatModel(context.bakeLayer(LAYER)),new MeerkatModel(context.bakeLayer(PUP_LAYER)),SHADOW);
    }

    /** The client's state: the server's, with WALK or RUN for an IDLE animal that is moving. Pure. */
    public static MeerkatRenderState.State stateFor(String serverState,float walkSpeed) {
        var state=MeerkatRenderState.State.valueOf(serverState);
        if(state!=MeerkatRenderState.State.IDLE||walkSpeed<=Gait.SETTLE) return state;
        return walkSpeed>RUN_SPEED?MeerkatRenderState.State.RUN:MeerkatRenderState.State.WALK;
    }

    /** How far the drawing is lowered, in blocks, for a burrow amount: {@code sink} 1 hides the whole body, PEEK's .6 leaves the head and
     *  shoulders out. A pup is drawn at .3 against the adult's .4 and sinks .6 as far. Pure. */
    public static float sinkBlocks(float sink,boolean baby) {
        return Math.clamp(sink,0F,1F)*MeerkatModel.SINK_UNITS*(baby?.6F:1F)/16F;
    }

    /** One step of the ease: every weight moves toward its target by {@code ticks / EASE_TICKS} at most. Pure. */
    public static void ease(float[] value,float[] target,float ticks) {
        float step=ticks/EASE_TICKS;
        for(int i=0;i<value.length;i++) value[i]=Math.clamp(value[i]+Math.clamp(target[i]-value[i],-step,step),0F,1F);
    }

    @Override public Identifier getTextureLocation(MeerkatRenderState state) {return state.isBaby?PUP_TEXTURE:TEXTURE;}
    @Override public MeerkatRenderState createRenderState() {return new MeerkatRenderState();}

    @Override public void extractRenderState(Meerkat meerkat,MeerkatRenderState state,float partialTicks) {
        super.extractRenderState(meerkat,state,partialTicks);
        // the contract declares its own isBaby (it shadows LivingEntityRenderState's, which the base renderer reads): keep both true
        state.isBaby=meerkat.isBaby();
        state.state=stateFor(meerkat.state().name(),state.walkAnimationSpeed);
        state.sink=meerkat.sink();
        state.scan=meerkat.scan();
        state.peckTicks=meerkat.peckTicks(partialTicks);
        state.guarded=meerkat.guarded();
        state.individual=meerkat.individual();
        var mix=eased.computeIfAbsent(meerkat,m->new float[MeerkatModel.POSES+1]);
        float dt=state.ageInTicks-mix[MeerkatModel.POSES];
        if(dt<0F||dt>20F) dt=20F;
        mix[MeerkatModel.POSES]=state.ageInTicks;
        var target=MeerkatModel.mixOf(state.state);
        float[] w=new float[MeerkatModel.POSES];
        System.arraycopy(mix,0,w,0,w.length);
        ease(w,target,dt);
        System.arraycopy(w,0,mix,0,w.length);
        if(state instanceof FabricRenderState f) f.setData(MeerkatModel.POSE,w);
    }

    /** Lowered into its hole, in world axes (before the model's flip). */
    @Override protected void setupRotations(MeerkatRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        poseStack.translate(0F,-sinkBlocks(state.sink,state.isBaby),0F);
    }
}
