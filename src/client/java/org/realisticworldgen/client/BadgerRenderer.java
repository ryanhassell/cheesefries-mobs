package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Badger;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** MORE FAUNA MF-I3. Draws the badger with the picked look ({@link BadgerModel}, look B) in its two skins: {@code textures/entity/badger/badger.png}
 *  and {@code badger_cub.png} (both 64 x 32). The cub is its own rig, already drawn at half size by the model, so it is drawn at scale 1
 *  (an {@link AgeableMobRenderer}: the cub model for a young one), the way the brown bear's cub is.
 *
 *  <p>The renderer copies the animal's render contract ({@link Badger#doing}, {@code burrowed}, {@code trend}, the display and bite flags,
 *  {@code phase}, {@code mouthFace}, {@code individual}) into a {@link BadgerRenderState}; the pure part is {@link #fill}, so the mapping
 *  is tested without an entity. Two things happen here and nowhere else: a HIDDEN badger draws NOTHING (the state is made invisible, and
 *  the shadow is dropped), and a DIG faces the bank, which is the opposite of the mouth's face ({@link #digYaw}). The sink into the
 *  sett is the model's ({@code BadgerModel}: the body falls {@link BadgerModel#SINK} units as {@code burrowed} goes 0 to 1, nose first
 *  going in and head first coming out), so no model point is above the ground at 1. */
public final class BadgerRenderer extends AgeableMobRenderer<Badger,BadgerRenderState,BadgerModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"badger"),"main");
    public static final ModelLayerLocation CUB_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"badger"),"cub");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/badger/badger.png"),
            CUB_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/badger/badger_cub.png");
    public static final float SHADOW=.3F;

    public BadgerRenderer(EntityRendererProvider.Context context) {
        super(context,new BadgerModel(context.bakeLayer(LAYER),false),new BadgerModel(context.bakeLayer(CUB_LAYER),true),SHADOW);
    }

    /** The skin of an adult or a cub. */
    public static Identifier texture(boolean cub) {return cub?CUB_TEXTURE:TEXTURE;}

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(BadgerRenderState state,MobBehaviour.Doing doing,boolean displaying,boolean biting,float burrowed,int trend,
                            double speed,float phase,Direction mouthFace,float individual,boolean cub) {
        state.state=BadgerRenderState.stateOf(doing,displaying,biting,burrowed,trend,speed);
        state.burrowed=burrowed;
        state.phase=phase;
        state.mouthFace=mouthFace;
        state.individual=individual;
        state.cub=cub;
        // A badger in the sett is not drawn at all.
        if(state.state==BadgerRenderState.State.HIDDEN) state.isInvisible=true;
    }

    /** The yaw a badger digging at a bank turns to: the opposite of the mouth's face (the face looks out of the bank, the badger is outside
     *  it), or the body's own yaw when there is no face. Pure. */
    public static float digYaw(BadgerRenderState.State state,Direction mouthFace,float bodyRot) {
        if(state!=BadgerRenderState.State.DIG||mouthFace==null||mouthFace.getAxis().isVertical()) return bodyRot;
        return mouthFace.getOpposite().toYRot();
    }

    @Override public Identifier getTextureLocation(BadgerRenderState state) {return texture(state.isBaby||state.cub);}
    @Override public BadgerRenderState createRenderState() {return new BadgerRenderState();}
    @Override public void extractRenderState(Badger badger,BadgerRenderState state,float partialTicks) {
        super.extractRenderState(badger,state,partialTicks);
        var motion=badger.getDeltaMovement();
        fill(state,badger.doing(),badger.displaying(),badger.biting(),badger.burrowed(),badger.trend(),Math.hypot(motion.x,motion.z),
                badger.phase(),badger.mouthFace(),badger.individual(),badger.isBaby());
    }
    @Override protected void setupRotations(BadgerRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,digYaw(state.state,state.mouthFace,bodyRot),scale);
    }
    @Override protected float getShadowRadius(BadgerRenderState state) {
        if(state.state==BadgerRenderState.State.HIDDEN) return 0F;
        return super.getShadowRadius(state)*(state.isBaby?BadgerModel.CUB_SCALE:1F);
    }
}
