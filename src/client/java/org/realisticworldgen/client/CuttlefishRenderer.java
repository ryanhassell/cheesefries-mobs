package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.CuttlefishRenderState.Pose;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Cuttlefish;
import org.realisticworldgen.fabric.fauna.CuttlefishRules;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Skin;

import java.util.Arrays;
import java.util.WeakHashMap;

/** MORE FAUNA MF-I16 (cuttlefish.md 9 and 10). Draws a cuttlefish with the picked look B ({@link CuttlefishModel}) in one of EIGHT skins of one layout,
 *  chosen by the entity's skin byte: the four bed skins (sand, rock, mud, weed), PALE (the deimatic display and the jet) and CLOUDS, three frames
 *  picked here from the tick count and the individual ({@link CuttlefishRules#cloudsFrame}) so the dark band streams toward the head with no extra sync.
 *
 *  <p>The pure parts are {@link #skinName} (the eight-skin table, tested against the files) and {@link #fill} (the entity's contract to the model's state).
 *  A change of pose is drawn as an ease over {@link #EASE_TICKS} ticks, never a jump. Scale 1, shadow .2 (a cod-sized animal). */
public final class CuttlefishRenderer extends MobRenderer<Cuttlefish,CuttlefishRenderState,CuttlefishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"cuttlefish"),"main");
    public static final float SHADOW=.2F;
    /** A change of pose is drawn as a blend over this many ticks (FAUNA-STANDARD 7 A7: at least 5). */
    public static final float EASE_TICKS=8F;
    /** Every skin of the install, in the order of the art folder. */
    public static final String[] SKINS={"sand","rock","mud","weed","pale","clouds_0","clouds_1","clouds_2"};

    public CuttlefishRenderer(EntityRendererProvider.Context context) {
        super(context,new CuttlefishModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The skin of a cuttlefish, without the folder: {@code sand|rock|mud|weed|pale}, or {@code clouds_<frame>} for CLOUDS. */
    public static String skinName(Skin skin,int cloudsFrame) {
        return skin==Skin.CLOUDS?"clouds_"+Mth.clamp(cloudsFrame,0,2):skin.name().toLowerCase(java.util.Locale.ROOT);
    }
    public static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/cuttlefish/cuttlefish_"+name+".png");
    }

    @Override public Identifier getTextureLocation(CuttlefishRenderState state) {
        return skin(skinName(state.skin,CuttlefishRules.cloudsFrame(Math.round(state.ageInTicks),state.individual)));
    }
    @Override public CuttlefishRenderState createRenderState() {return new CuttlefishRenderState();}

    /** The whole mapping from the animal's contract to the model's state, pure. Out of the water the pose is STRANDED whatever the mode says. */
    public static void fill(CuttlefishRenderState state,CuttlefishRules.Mode mode,boolean inWater,Skin skin,float individual,float fin,float armRaise,
                            float flatten,float tentacle,int settleAge,int inkAge) {
        state.pose=inWater?Pose.valueOf(mode.name()):Pose.STRANDED;
        state.skin=skin;
        state.individual=individual;
        state.fin=fin;
        state.armRaise=Mth.clamp(armRaise,0F,1F);
        state.flatten=Mth.clamp(flatten,0F,1F);
        state.tentacle=Mth.clamp(tentacle,0F,1F);
        state.settleAge=Math.max(0,settleAge);
        state.inkAge=inkAge;
    }

    /** The weights of each cuttlefish, kept between frames (the render state is new every frame); slot n of the array is the tick they were last moved at. */
    private final WeakHashMap<Cuttlefish,float[]> weights=new WeakHashMap<>();

    @Override public void extractRenderState(Cuttlefish entity,CuttlefishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.mode(),entity.inWater(),entity.skin(),entity.individual(),entity.fin(partialTicks),entity.armRaise(partialTicks),
                entity.flatten(partialTicks),entity.tentacle(),entity.settleAge(),entity.inkAge());
        int n=Pose.values().length;
        float now=entity.tickCount+partialTicks;
        var w=weights.computeIfAbsent(entity,e->start(n,state.pose,now));
        float dt=now-w[n];
        if(dt<0F||dt>40F) {Arrays.fill(w,0,n,0F);w[state.pose.ordinal()]=1F;dt=0F;}
        easeTo(w,state.pose,dt);
        w[n]=now;
        state.weight=Arrays.copyOf(w,n);
    }
    private static float[] start(int n,Pose p,float now) {
        var w=new float[n+1];w[p.ordinal()]=1F;w[n]=now;return w;
    }

    /** Moves each weight toward the one-hot of {@code target} by {@code dt / EASE_TICKS} of the way. Pure; the sum stays 1. */
    public static void easeTo(float[] w,Pose target,float dt) {
        float k=Mth.clamp(dt/EASE_TICKS,0F,1F);
        int n=Pose.values().length;
        for(int i=0;i<n;i++) w[i]+=((i==target.ordinal()?1F:0F)-w[i])*k;
    }
}
