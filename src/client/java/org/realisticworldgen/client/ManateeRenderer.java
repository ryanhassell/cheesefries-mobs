package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Manatee;

import java.util.Arrays;
import java.util.WeakHashMap;

/** MORE FAUNA MF-I20. Draws a manatee with its picked look ({@link ManateeModel}, look A) and its three skins:
 *  {@code textures/entity/manatee/manatee.png} (the clean adult, 128 x 80), {@code manatee_algae.png} (one adult in three, by UUID) and
 *  {@code manatee_calf.png} (64 x 32, never algae).
 *
 *  An {@link AgeableMobRenderer} on the calf: a calf has a rig and a skin of its own (the pick), drawn at the size it was picked at, so
 *  its render scale is 1 and the model is not halved a second time. What it takes off the entity: the pose as a {@link Manatee.Pose}, the
 *  phase, the UUID's {@code individual}, the algae flag and the turn. The pose is not drawn as a snap: {@link #easeTo} moves a weight for
 *  each state toward the new one over {@link #EASE_TICKS}, and the model mixes the ten poses by those weights. */
public final class ManateeRenderer extends AgeableMobRenderer<Manatee,ManateeRenderState,ManateeModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"manatee"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"manatee"),"calf");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/manatee/manatee.png"),
            ALGAE_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/manatee/manatee_algae.png"),
            CALF_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/manatee/manatee_calf.png");
    public static final float SHADOW=.6F;
    /** Ticks a blend between two states takes (A7: at least five). */
    public static final float EASE_TICKS=8F;

    public ManateeRenderer(EntityRendererProvider.Context context) {
        super(context,new ManateeModel(context.bakeLayer(LAYER)),new ManateeModel(context.bakeLayer(CALF_LAYER)),SHADOW);
    }

    /** The skin: the calf's, else the algae adult's (one adult in three by UUID), else the clean one. */
    public static Identifier skin(boolean calf,boolean algae) {return calf?CALF_TEXTURE:algae?ALGAE_TEXTURE:TEXTURE;}

    @Override public Identifier getTextureLocation(ManateeRenderState state) {return skin(state.calf,state.algae);}
    @Override public ManateeRenderState createRenderState() {return new ManateeRenderState();}

    /** Per manatee, kept between frames (the render state is new every frame): the weights, then the tick they were last moved at, then
     *  the smoothed turn. */
    private final WeakHashMap<Manatee,float[]> memory=new WeakHashMap<>();

    @Override public void extractRenderState(Manatee entity,ManateeRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.pose=entity.pose();
        state.phase=entity.phase();
        state.individual=entity.individual();
        state.calf=entity.isBaby();
        state.nuzzle=!state.calf&&state.pose==Manatee.Pose.GRAZE?entity.nuzzle(partialTicks):0F;
        state.algae=entity.algae();
        if(state.calf) state.scale=1F;
        int n=Manatee.Pose.values().length;
        float now=entity.tickCount+partialTicks;
        var w=memory.computeIfAbsent(entity,e->start(n,state.pose,now));
        float dt=now-w[n];
        if(dt<0F||dt>40F) {Arrays.fill(w,0,n,0F);w[state.pose.ordinal()]=1F;w[n+1]=0F;dt=0F;}
        easeTo(w,state.pose,dt);
        float raw=Math.clamp(Mth.wrapDegrees(entity.yBodyRot-entity.yBodyRotO)/6F,-1F,1F);
        w[n+1]+=(raw-w[n+1])*Math.clamp(dt/10F,0F,1F);
        w[n]=now;
        state.weight=Arrays.copyOf(w,n);
        state.turn=w[n+1];
    }
    private static float[] start(int n,Manatee.Pose pose,float now) {
        var w=new float[n+2];w[pose.ordinal()]=1F;w[n]=now;return w;
    }

    /** Moves each weight toward the one-hot of {@code target} by {@code dt / EASE_TICKS} of the way. Pure; the sum stays 1. */
    public static void easeTo(float[] w,Manatee.Pose target,float dt) {
        float k=Math.clamp(dt/EASE_TICKS,0F,1F);
        int n=Manatee.Pose.values().length;
        for(int i=0;i<n;i++) w[i]+=((i==target.ordinal()?1F:0F)-w[i])*k;
    }
}
