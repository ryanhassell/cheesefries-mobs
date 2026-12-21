package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.AntlerYear.Stage;
import org.realisticworldgen.fabric.fauna.RedDeer;
import org.realisticworldgen.fabric.mob.ClashGoal;

import java.util.Arrays;
import java.util.WeakHashMap;

/** MORE FAUNA MF-I1 (red_deer.md 9 and 10). Draws a red deer with the picked look B ({@link RedDeerModel}) in one of NINE skins, picked by
 *  sex, coat and rack stage ({@link #skinName}); the calf has its own layer and its one skin.
 *
 *  <p>The hind is the stag's rig at SCALE .88: the entity's attribute scales it (vanilla's {@code scale} reads it off the render state),
 *  so nothing here scales it again. The calf is its own build, drawn at scale 1 (the brown bear cub's way).
 *
 *  <p>The pure part is {@link #fill}: the mapping from what the entity tells the client to the render contract, tested without an entity.
 *  {@link #skinName} is the other pure part: the nine-skin table, tested against the files. */
public final class RedDeerRenderer extends AgeableMobRenderer<RedDeer,RedDeerRenderState,RedDeerModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"red_deer"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"red_deer"),"calf");
    public static final float SHADOW=.6F;
    /** The walk speed (the game's walkAnimationSpeed) above which the walk is a trot, and the trot a gallop. MF-I1a tunes the gaits. */
    public static final float TROT_AT=.55F,GALLOP_AT=.85F;
    /** A change of state is drawn as a blend over this many ticks (FAUNA-STANDARD 7 A7: at least 5). */
    public static final float EASE_TICKS=8F;

    public RedDeerRenderer(EntityRendererProvider.Context context) {
        super(context,new RedDeerModel(context.bakeLayer(LAYER)),new RedDeerModel(context.bakeLayer(CALF_LAYER)),SHADOW);
    }

    /** The skin of a deer, without the folder: {@code calf}, {@code hind_summer|hind_winter}, or {@code stag_<summer|winter>_<bud|velvet|hard>}.
     *  HARD and HALF show the hard antler; VELVET its own; BUD and CAST the bud skin, whose head top carries the painted pedicles a cast
     *  stag shows when both planes are hidden. */
    public static String skinName(boolean baby,RedDeerRenderState.Sex sex,RedDeerRenderState.Coat coat,Stage rack) {
        if(baby) return "calf";
        String c=coat==RedDeerRenderState.Coat.WINTER?"winter":"summer";
        if(sex!=RedDeerRenderState.Sex.STAG) return "hind_"+c;
        String r=switch(rack==null?Stage.HARD:rack) {
            case VELVET->"velvet";
            case BUD,CAST->"bud";
            default->"hard";};
        return "stag_"+c+"_"+r;
    }

    /** Every skin of the install, in the order of the art folder. */
    public static final String[] SKINS={"calf","hind_summer","hind_winter","stag_summer_bud","stag_summer_velvet","stag_summer_hard",
            "stag_winter_bud","stag_winter_velvet","stag_winter_hard"};

    public static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/red_deer/red_deer_"+name+".png");
    }

    @Override public Identifier getTextureLocation(RedDeerRenderState state) {
        return skin(skinName(state.isBaby,state.sex,state.coat,state.rack));
    }
    @Override public RedDeerRenderState createRenderState() {return new RedDeerRenderState();}

    /** The whole mapping from the animal's contract to the model's state, pure. {@code speed} is the game's walkAnimationSpeed. */
    public static void fill(RedDeerRenderState state,boolean male,boolean winter,Stage rack,boolean halfLeftFallen,RedDeer.Work work,
                            ClashGoal.Beat beat,float phase,float individual,float speed) {
        state.sex=male?RedDeerRenderState.Sex.STAG:RedDeerRenderState.Sex.HIND;
        state.coat=winter?RedDeerRenderState.Coat.WINTER:RedDeerRenderState.Coat.SUMMER;
        state.baby=state.isBaby;
        state.rack=rack;
        state.halfSide=halfLeftFallen;
        state.phase=phase;
        state.saltHeight=work==RedDeer.Work.LICK?phase*.5F:0;
        state.beat=beat;
        state.individual=individual;
        state.gait=speed>=GALLOP_AT?2:speed>=TROT_AT?1:0;
        state.state=switch(work) {
            case GRAZE->RedDeerRenderState.State.GRAZE;
            case LICK->state.isBaby?RedDeerRenderState.State.IDLE:RedDeerRenderState.State.LICK;
            case ALERT->RedDeerRenderState.State.ALERT;
            case LIE->RedDeerRenderState.State.LIE;
            case ROAR->RedDeerRenderState.State.ROAR;
            case CLASH->RedDeerRenderState.State.CLASH;
            case CAST->RedDeerRenderState.State.CAST;
            case SWIM->RedDeerRenderState.State.SWIM;
            case IDLE->speed<.05F?RedDeerRenderState.State.IDLE
                    :state.gait==2?RedDeerRenderState.State.GALLOP:state.gait==1?RedDeerRenderState.State.TROT:RedDeerRenderState.State.WALK;};
    }

    /** The weights of each deer, kept between frames (the render state is new every frame); slot n stores the tick, n+1 the last salt height. */
    private final WeakHashMap<RedDeer,float[]> weights=new WeakHashMap<>();

    @Override public void extractRenderState(RedDeer entity,RedDeerRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.male(),entity.winter(),entity.rack(),entity.castsLeftFirst(),entity.work(),entity.clashBeat(),entity.phase(),
                MobAnimations.individual(entity.getUUID()),state.walkAnimationSpeed);
        int n=RedDeerRenderState.State.values().length;
        float now=entity.tickCount+partialTicks;
        var w=weights.computeIfAbsent(entity,e->start(n,state.state,now));
        float dt=now-w[n];
        if(dt<0F||dt>40F) {Arrays.fill(w,0,n,0F);w[state.state.ordinal()]=1F;dt=0F;}
        easeTo(w,state.state,dt);
        w[n]=now;
        if(state.state==RedDeerRenderState.State.LICK)w[n+1]=state.saltHeight;
        else state.saltHeight=w[n+1];
        state.weight=Arrays.copyOf(w,n);
    }
    private static float[] start(int n,RedDeerRenderState.State s,float now) {
        var w=new float[n+2];w[s.ordinal()]=1F;w[n]=now;return w;
    }

    /** Moves each weight toward the one-hot of {@code target} by {@code dt / EASE_TICKS} of the way. Pure; the sum stays 1. */
    public static void easeTo(float[] w,RedDeerRenderState.State target,float dt) {
        float k=Math.clamp(dt/EASE_TICKS,0F,1F);
        int n=RedDeerRenderState.State.values().length;
        for(int i=0;i<n;i++) w[i]+=((i==target.ordinal()?1F:0F)-w[i])*k;
    }
}
