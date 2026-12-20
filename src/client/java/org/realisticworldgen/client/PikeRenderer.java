package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Pike;

import java.util.Arrays;
import java.util.WeakHashMap;

/** MORE FAUNA MF-I18. Draws a pike with its picked look ({@link PikeModel}, look B) in its one skin
 *  {@code textures/entity/pike/pike.png} (32 x 32). A fish has no young and no second skin; its size is the entity's SCALE attribute
 *  (.70 to 1.30 per fish), applied by the base renderer as the catfish's giants are: this renderer has no scale of its own.
 *
 *  What it takes off the entity: the {@link Pike.Mode}, the coil side and the UUID's {@code individual}. A mode is not drawn as a snap:
 *  {@link #easeTo} moves a weight for each mode toward the new one over {@link #easeTicks} ticks (a strike is the one quick blend: its pose
 *  begins as the coil's S, so it can be entered at once), and the model mixes the ten poses by those weights. It also keeps the ticks since the
 *  mode last changed ({@link PikeRenderState#since}), which the strike's unwind and the swallow's shakes read. Out of the water the fish is
 *  laid on its side and flops, as the catfish is. */
public final class PikeRenderer extends MobRenderer<Pike,PikeRenderState,PikeModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"pike"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/pike/pike.png");
    public static final float SHADOW=.25F;
    /** Ticks a blend between two modes takes (A7: at least five), and the quicker ones: into the coil, and into the strike. */
    public static final float EASE_TICKS=6F,COIL_EASE_TICKS=3F,STRIKE_EASE_TICKS=1F;

    public PikeRenderer(EntityRendererProvider.Context context) {
        super(context,new PikeModel(context.bakeLayer(LAYER)),SHADOW);
    }

    @Override public Identifier getTextureLocation(PikeRenderState state) {return TEXTURE;}
    @Override public PikeRenderState createRenderState() {return new PikeRenderState();}

    @Override protected void setupRotations(PikeRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        if(!state.isInWater) {
            // Vanilla's fish out of water: a flop, then on the side.
            poseStack.rotateDegrees(Axis.YP,4.3F*Mth.sin(.6F*state.ageInTicks));
            poseStack.translate(.1F,.1F,-.1F);
            poseStack.rotateDegrees(Axis.ZP,90F);
        }
    }

    /** The weights of each pike, kept between frames (the render state is new every frame): slot n of the array is the tick they were last
     *  moved at, slot n+1 the mode ordinal last seen, slot n+2 the tick that mode began at. */
    private final WeakHashMap<Pike,float[]> weights=new WeakHashMap<>();

    @Override public void extractRenderState(Pike entity,PikeRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.mode=entity.mode();
        state.coilSide=entity.coilSide();
        state.individual=entity.individual();
        int n=Pike.Mode.values().length;
        float now=entity.tickCount+partialTicks;
        var w=weights.computeIfAbsent(entity,e->start(n,state.mode,now));
        float dt=now-w[n];
        if(dt<0F||dt>40F) {Arrays.fill(w,0,n,0F);w[state.mode.ordinal()]=1F;w[n+1]=state.mode.ordinal();w[n+2]=now;dt=0F;}
        if((int)w[n+1]!=state.mode.ordinal()) {w[n+1]=state.mode.ordinal();w[n+2]=now;}
        easeTo(w,state.mode,dt);
        w[n]=now;
        state.weight=Arrays.copyOf(w,n);
        state.since=Math.max(0F,now-w[n+2]);
    }
    private static float[] start(int n,Pike.Mode m,float now) {
        var w=new float[n+3];w[m.ordinal()]=1F;w[n]=now;w[n+1]=m.ordinal();w[n+2]=now;return w;
    }

    /** Ticks a blend into this mode takes. */
    public static float easeTicks(Pike.Mode target) {
        return switch(target) {case STRIKE->STRIKE_EASE_TICKS;case COIL->COIL_EASE_TICKS;default->EASE_TICKS;};
    }

    /** Moves each weight toward the one-hot of {@code target} by {@code dt / easeTicks} of the way. Pure; the sum stays 1. */
    public static void easeTo(float[] w,Pike.Mode target,float dt) {
        float k=Math.clamp(dt/easeTicks(target),0F,1F);
        int n=Pike.Mode.values().length;
        for(int i=0;i<n;i++) w[i]+=((i==target.ordinal()?1F:0F)-w[i])*k;
    }
}
