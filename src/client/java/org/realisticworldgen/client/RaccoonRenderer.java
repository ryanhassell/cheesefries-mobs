package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.core.Direction;
import org.realisticworldgen.fabric.fauna.RaccoonClimb;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Raccoon;

import java.util.Arrays;
import java.util.WeakHashMap;

/** MORE FAUNA MF-I4. Draws a raccoon with its picked look ({@link RaccoonModel}, look B) and its two skins,
 *  {@code textures/entity/raccoon/raccoon.png} (64 x 32) and {@code raccoon_kit.png} (64 x 32).
 *
 *  An {@link AgeableMobRenderer} on the kit: a kit has a rig and a skin of its own (the pick). The entity gives a kit the scale
 *  attribute .5 ({@code Raccoon.setKit}); the picked kit is already drawn at the size it was picked at (about two thirds of the adult's
 *  length, the bigger head), so the render state's scale is set to 1 for a kit and the model is NOT halved a second time. The
 *  hitbox keeps the entity's own .15 x .2 (a behaviour file; reported).
 *
 *  What it takes off the entity: the pose byte as a {@link RaccoonRenderState.State}, the strike amount, the kit flag and the UUID's
 *  {@code individual}. The pose is not drawn as a snap: {@link #easeTo} moves a weight for each state toward the new one over
 *  {@link #EASE_TICKS}, and the model mixes the twelve poses by those weights. The piece the raccoon carries is {@link HeldMeat}'s,
 *  drawn in the jaws while it walks and in the hands in DOUSE and EAT (two layers, each shown by {@link RaccoonModel#inHands}). */
public final class RaccoonRenderer extends AgeableMobRenderer<Raccoon,RaccoonRenderState,RaccoonModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"raccoon"),"main");
    public static final ModelLayerLocation KIT_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"raccoon"),"kit");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/raccoon/raccoon.png"),
            KIT_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/raccoon/raccoon_kit.png");
    public static final float SHADOW=.25F;
    /** Ticks a blend between two states takes (A7: at least five). */
    public static final float EASE_TICKS=6F;

    public RaccoonRenderer(EntityRendererProvider.Context context) {
        super(context,new RaccoonModel(context.bakeLayer(LAYER)),new RaccoonModel(context.bakeLayer(KIT_LAYER)),SHADOW);
        addLayer(new Gate(this,new HeldMeat.Layer<>(this,RaccoonModel::toMouth,HeldMeat.RACCOON,HeldMeat.RACCOON_KIT),false));
        addLayer(new Gate(this,new HeldMeat.Layer<>(this,RaccoonModel::toHands,HeldMeat.RACCOON_HANDS,HeldMeat.RACCOON_KIT_HANDS),true));
    }

    /** Shows the wrapped layer only while the item is (not) carried in the hands. */
    private static final class Gate extends RenderLayer<RaccoonRenderState,RaccoonModel> {
        private final HeldMeat.Layer<RaccoonRenderState,RaccoonModel> layer;
        private final boolean hands;
        Gate(RenderLayerParent<RaccoonRenderState,RaccoonModel> parent,HeldMeat.Layer<RaccoonRenderState,RaccoonModel> layer,boolean hands) {
            super(parent);this.layer=layer;this.hands=hands;
        }
        @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,RaccoonRenderState state,float yaw,float pitch) {
            if(RaccoonModel.inHands(state)==hands) layer.submit(pose,collector,light,state,yaw,pitch);
        }
    }

    @Override public Identifier getTextureLocation(RaccoonRenderState state) {return state.kit?KIT_TEXTURE:TEXTURE;}
    @Override public RaccoonRenderState createRenderState() {return new RaccoonRenderState();}

    /** The weights of each raccoon, kept between frames (the render state is new every frame) and the tick they were last moved at. */
    private final WeakHashMap<Raccoon,float[]> weights=new WeakHashMap<>();

    @Override public void extractRenderState(Raccoon entity,RaccoonRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.state=RaccoonRenderState.State.values()[Math.clamp(entity.pose().ordinal(),0,RaccoonRenderState.State.values().length-1)];
        state.strike=entity.strike();
        state.kit=entity.isKit();
        state.isBaby=state.kit;
        if(state.kit) state.scale=1F;
        state.individual=entity.individual();
        readVisit(entity,state,partialTicks);
        HeldMeat.extract(entity,state);
        // slot n of the array is the weights, slot n+1 the tick they were last moved at
        int n=RaccoonRenderState.State.values().length;
        float now=entity.tickCount+partialTicks;
        var w=weights.computeIfAbsent(entity,e->start(n,state.state,now));
        float dt=now-w[n];
        if(dt<0F||dt>40F) {Arrays.fill(w,0,n,0F);w[state.state.ordinal()]=1F;dt=0F;}
        easeTo(w,state.state,dt);
        w[n]=now;
        state.weight=Arrays.copyOf(w,n);
    }
    static void readVisit(Raccoon entity,RaccoonRenderState state,float partialTicks) {
        long visit=entity.treeVisit();
        state.climb=-1;
        // Mount, lead and equipment updates can arrive before the end of the visit.
        if(visit<0||state.kit||!entity.held().isEmpty()||entity.isNoAi()||entity.mayBeLeashed()
                ||entity.isPassenger()||entity.isVehicle()||!entity.hasPose(net.minecraft.world.entity.Pose.STANDING)) return;
        float age=entity.level().getGameTime()-visit/4+partialTicks;
        if(age<0||age>=RaccoonClimb.END) return;
        var side=Direction.from2DDataValue((int)(visit&3));
        state.climb=age;
        state.barkGap=(float)RaccoonClimb.gap(state.x,state.z,side);
        state.bodyRot=(age<RaccoonClimb.TURN?side:side.getOpposite()).toYRot();
    }

    private static float[] start(int n,RaccoonRenderState.State s,float now) {
        var w=new float[n+1];w[s.ordinal()]=1F;w[n]=now;return w;
    }

    /** Moves each weight toward the one-hot of {@code target} by {@code dt / EASE_TICKS} of the way. Pure; the sum stays 1. */
    public static void easeTo(float[] w,RaccoonRenderState.State target,float dt) {
        float k=Math.clamp(dt/EASE_TICKS,0F,1F);
        int n=RaccoonRenderState.State.values().length;
        for(int i=0;i<n;i++) w[i]+=((i==target.ordinal()?1F:0F)-w[i])*k;
    }
}
