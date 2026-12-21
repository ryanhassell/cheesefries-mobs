package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.ReefShark;
import org.realisticworldgen.fabric.mob.SwimMotion;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.Arrays;
import java.util.WeakHashMap;

/** MORE FAUNA MF-I13. Draws a reef shark with its picked look ({@link ReefSharkModel}, look A) and its three skins: {@code reef_shark.png}
 *  (64 x 32), {@code reef_shark_pup.png} (64 x 16) and {@code reef_shark_strike.png}, the adult with the pale lid typed over the eye (the
 *  nictitating membrane closes for the 6 ticks of the lunge, Must 9).
 *
 *  An {@link AgeableMobRenderer} on the pup: a pup has a rig and a skin of its own (the pick, 10 units long against the adult's 24). The picked pup
 *  is already drawn at the size it was picked at, so the render state's scale and age scale are set to 1 and the model is NOT halved a second
 *  time. The hitbox keeps the entity's own .25 x .2 (a behaviour file).
 *
 *  What it takes off the entity: the act, the synced beat and tell counter, the pup flag, the UUID's {@code individual}, and (client side, one
 *  object per shark ticked once a game tick) how much of each act is in the pose, the stroke's phase, how hard it is turning and its pitch. */
public final class ReefSharkRenderer extends AgeableMobRenderer<ReefShark,ReefSharkRenderState,ReefSharkModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"reef_shark"),"main");
    public static final ModelLayerLocation PUP_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"reef_shark"),"pup");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/reef_shark/reef_shark.png"),
            PUP_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/reef_shark/reef_shark_pup.png"),
            STRIKE_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/reef_shark/reef_shark_strike.png");
    public static final float SHADOW=.3F,PUP_SHADOW=.15F;
    /** The tell the behaviour shows, in ticks ({@code ReefStrikeGoal}: 10). */
    public static final int TELL_TICKS=10;

    public ReefSharkRenderer(EntityRendererProvider.Context context) {
        super(context,new ReefSharkModel(context.bakeLayer(LAYER),false),new ReefSharkModel(context.bakeLayer(PUP_LAYER),true),SHADOW);
    }

    /** How far into its pose the tell is, 0 to 1, from the behaviour's progress (0 to 1 over the ten ticks): the pose is in by 40% of the tell and then
     *  HELD to the lunge (Must 9), not a ramp that is still climbing when the jaws open. */
    public static float tellStrength(float progress) {return Math.min(1F,Math.max(0F,progress)*2.5F);}

    /** The skin: the pup's, the adult's with the lid shut for the lunge, or the adult's. */
    public static Identifier textureOf(boolean baby,ReefShark.Act act) {
        return baby?PUP_TEXTURE:act==ReefShark.Act.STRIKE?STRIKE_TEXTURE:TEXTURE;
    }
    @Override public Identifier getTextureLocation(ReefSharkRenderState state) {return textureOf(state.baby,state.act);}
    @Override public ReefSharkRenderState createRenderState() {return new ReefSharkRenderState();}
    @Override protected float getShadowRadius(ReefSharkRenderState state) {return state.baby?PUP_SHADOW:SHADOW;}

    /** What each shark keeps between frames (the render state is new every frame): its motion, and the swim numbers measured off the entity. */
    private static final class Kept {
        final ReefSharkMotion motion=new ReefSharkMotion();
        final SwimMotion swim=new SwimMotion(8F,.05F,0F,0F);
    }
    private final WeakHashMap<ReefShark,Kept> kept=new WeakHashMap<>();

    @Override public void extractRenderState(ReefShark entity,ReefSharkRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.act=entity.act();
        state.beat=entity.beat();
        state.tellTicks=entity.tellTicks();
        state.baby=entity.isBaby();
        state.isBaby=state.baby;
        // the pick's pup is drawn at its own size: nothing halves it a second time
        state.scale=1F;
        state.ageScale=1F;
        state.individual=(entity.getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;
        state.tell=tellStrength(Tell.progress(state.tellTicks,TELL_TICKS));
        var k=kept.computeIfAbsent(entity,e->new Kept());
        if(k.motion.lastTick!=entity.tickCount) {
            k.motion.lastTick=entity.tickCount;
            k.motion.tick(state.act,state.beat);
            k.swim.tick(entity);
        }
        state.weight=Arrays.copyOf(k.motion.weight,k.motion.weight.length);
        state.stroke=k.motion.stroke(partialTicks);
        state.turn=k.swim.turn(partialTicks);
        state.pitch=k.swim.pitch(partialTicks);
        state.glance=entity.glance(partialTicks);
    }
}
