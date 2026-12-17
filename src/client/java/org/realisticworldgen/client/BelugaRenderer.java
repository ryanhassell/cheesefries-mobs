package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Beluga;

import java.util.Arrays;
import java.util.WeakHashMap;

/** MORE FAUNA MF-I11 (beluga.md 9 and 10). Draws a beluga with the picked look B ({@link BelugaModel}) in one of THREE skins: the white adult once
 *  it has moulted, the yellowed adult before the moult (a palette swap of the same grid: the back and flanks cream, the belly white), and the slate
 *  calf, which has its own layer.
 *
 *  <p>A bull is the same type at {@code Attributes.SCALE} 1.12: the entity's attribute scales it (vanilla's {@code scale} reads it off the render
 *  state), so nothing here scales it again. The calf is its own build (L 24), drawn at scale 1 as the red deer calf is: vanilla's age scale is not
 *  applied by the renderer, and the entity's box is already the calf's.
 *
 *  <p>The pure parts are {@link #fill} (the entity's contract to the model's state) and {@link #skinName} (the three-skin table). */
public final class BelugaRenderer extends AgeableMobRenderer<Beluga,BelugaRenderState,BelugaModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"beluga"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"beluga"),"calf");
    public static final float SHADOW=.45F;
    /** A change of state is drawn as a blend over this many ticks (FAUNA-STANDARD 7 A7: at least 5). */
    public static final float EASE_TICKS=8F;
    /** Every skin of the install, in the order of the art folder. */
    public static final String[] SKINS={"beluga","beluga_yellowed","beluga_calf"};

    public BelugaRenderer(EntityRendererProvider.Context context) {
        super(context,new BelugaModel(context.bakeLayer(LAYER)),new BelugaModel(context.bakeLayer(CALF_LAYER)),SHADOW);
    }

    /** The skin of a beluga, without the folder or the extension: the calf's slate, the white of a moulted adult, or the yellowed one before the moult. */
    public static String skinName(boolean calf,boolean moulted) {
        return calf?"beluga_calf":moulted?"beluga":"beluga_yellowed";
    }

    public static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/beluga/"+name+".png");
    }

    @Override public Identifier getTextureLocation(BelugaRenderState state) {return skin(skinName(state.isBaby,state.moulted));}
    @Override public BelugaRenderState createRenderState() {return new BelugaRenderState();}

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(BelugaRenderState state,Beluga.Work work,float progress,boolean moulted,boolean bull,boolean calf,float individual) {
        state.pose=switch(work) {
            case IDLE->BelugaRenderState.Pose.IDLE;
            case SWIM->BelugaRenderState.Pose.SWIM;
            case FLEE->BelugaRenderState.Pose.FLEE;
            case BLOW->BelugaRenderState.Pose.BLOW;
            case DIVE->BelugaRenderState.Pose.DIVE;
            case SING->BelugaRenderState.Pose.SING;
            case RUB->BelugaRenderState.Pose.RUB;
            case FEED->BelugaRenderState.Pose.FEED;
            case SPYHOP->BelugaRenderState.Pose.SPYHOP;};
        state.progress=progress;
        state.moulted=moulted;
        state.bull=bull;
        state.calf=calf;
        state.individual=individual;
    }

    /** The weights of each beluga, kept between frames (the render state is new every frame); slot n of the array is the tick they were last moved at. */
    private final WeakHashMap<Beluga,float[]> weights=new WeakHashMap<>();

    @Override public void extractRenderState(Beluga entity,BelugaRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.working(),entity.phase(),entity.moulted(),entity.bull(),entity.isBaby(),MobAnimations.individual(entity.getUUID()));
        int n=BelugaRenderState.Pose.values().length;
        float now=entity.tickCount+partialTicks;
        var w=weights.computeIfAbsent(entity,e->start(n,state.pose,now));
        float dt=now-w[n];
        if(dt<0F||dt>40F) {Arrays.fill(w,0,n,0F);w[state.pose.ordinal()]=1F;dt=0F;}
        easeTo(w,state.pose,dt);
        w[n]=now;
        state.weight=Arrays.copyOf(w,n);
    }
    private static float[] start(int n,BelugaRenderState.Pose s,float now) {
        var w=new float[n+1];w[s.ordinal()]=1F;w[n]=now;return w;
    }

    /** Moves each weight toward the one-hot of {@code target} by {@code dt / EASE_TICKS} of the way. Pure; the sum stays 1. */
    public static void easeTo(float[] w,BelugaRenderState.Pose target,float dt) {
        float k=Mth.clamp(dt/EASE_TICKS,0F,1F);
        int n=BelugaRenderState.Pose.values().length;
        for(int i=0;i<n;i++) w[i]+=((i==target.ordinal()?1F:0F)-w[i])*k;
    }
}
