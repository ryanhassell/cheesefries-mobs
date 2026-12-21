package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.RockHyraxRenderState.Pose;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.RockHyrax;

import java.util.WeakHashMap;

/** MORE FAUNA MF-I9. Draws the rock hyrax ({@link RockHyraxModel}, look A) in its one coat, the pup on its own sheet and its own half-size
 *  layer (the game's baby scale is NOT applied on top: the pup's layer is already half a hyrax, as the brown bear's cub is).
 *
 *  <p>The server decides the states it can ({@link RockHyrax.Work}); this class adds the three the speed decides ({@link #pose}): the walk, the
 *  scurry and the hop. The model is shared by every hyrax, so the easing of one pose into the next is done here, per animal, in a
 *  {@link Blend} that keeps the weights of the eleven poses and moves them toward the pose the animal is in over {@link #EASE_TICKS}. */
public final class RockHyraxRenderer extends AgeableMobRenderer<RockHyrax,RockHyraxRenderState,RockHyraxModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"rock_hyrax"),"main");
    public static final ModelLayerLocation YOUNG_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"rock_hyrax"),"young");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/rock_hyrax/rock_hyrax.png"),
            YOUNG_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/rock_hyrax/rock_hyrax_young.png");
    static final float SHADOW=.2F;

    public static final float MOVING_AT=.04F,SCURRY_AT=.65F;
    /** A change of pose is eased over this many ticks (FAUNA-STANDARD A7: at least 5). */
    public static final float EASE_TICKS=6F;
    /** A hop's airborne arc is read from the vertical speed: a take-off at about this speed (blocks a tick) and a fall at about this one. */
    static final float RISE=.6F,FALL=.5F;
    /** After a landing the absorb lasts this many ticks. */
    static final float LANDING_TICKS=5F;

    public RockHyraxRenderer(EntityRendererProvider.Context context) {
        super(context,new RockHyraxModel(context.bakeLayer(LAYER),false),new RockHyraxModel(context.bakeLayer(YOUNG_LAYER),true),SHADOW);
    }

    /** Called from {@link MoreFaunaClient}'s slot. */
    public static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(LAYER,RockHyraxModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(YOUNG_LAYER,RockHyraxModel::createYoungLayer);
    }

    /** The pose the animal is in, pure: a hyrax off the ground hops, one moving walks or scurries, else what the server says. */
    public static Pose pose(RockHyrax.Work work,boolean airborne,float walkSpeed) {
        if(airborne) return Pose.HOP;
        if(walkSpeed>=SCURRY_AT) return Pose.SCURRY;
        if(walkSpeed>=MOVING_AT) return Pose.WALK;
        return switch(work) {
            case IDLE -> Pose.IDLE;
            case FEED -> Pose.FEED;
            case BASK -> Pose.BASK;
            case SENTRY -> Pose.SENTRY;
            case ALARM -> Pose.ALARM;
            case SHELTER -> Pose.SHELTER;
            case SLEEP -> Pose.SLEEP;
            case SING -> Pose.SING;
            case SHADE -> Pose.SHADE;
        };
    }

    /** The phase of a hop from the vertical speed, pure: rising from the spring to the top (.3 to .5), falling from the top to the reach (.5 to
     *  .8). {@code rise} is the speed at take-off. */
    public static float hopPhase(double vy,double rise) {
        if(vy>=0) return .3F+.2F*(1F-(float)Math.clamp(vy/Math.max(.05,rise),0,1));
        return .5F+.3F*(float)Math.clamp(-vy/FALL,0,1);
    }

    /** The weights of the poses of one animal and the little it remembers of its hop. */
    public static final class Blend {
        final float[] weight=new float[Pose.values().length];
        float last=Float.NaN,rise=RISE,landedAt=Float.NEGATIVE_INFINITY;
        boolean wasAir;

        /** Moves the weights toward {@code target} by the ticks since the last call; the first call snaps. */
        public void ease(Pose target,float now) {
            float dt=Float.isNaN(last)?EASE_TICKS:Math.clamp(now-last,0F,EASE_TICKS);
            last=now;
            float step=dt/EASE_TICKS,total=0F;
            for(int i=0;i<weight.length;i++) {
                float to=i==target.ordinal()?1F:0F;
                weight[i]+=Math.clamp(to-weight[i],-step,step);
                total+=weight[i];
            }
            for(int i=0;i<weight.length;i++) weight[i]/=total;
        }
    }

    private final WeakHashMap<RockHyrax,Blend> blends=new WeakHashMap<>();

    @Override public Identifier getTextureLocation(RockHyraxRenderState state) {return state.isBaby?YOUNG_TEXTURE:TEXTURE;}
    @Override public RockHyraxRenderState createRenderState() {return new RockHyraxRenderState();}

    @Override public void extractRenderState(RockHyrax hyrax,RockHyraxRenderState state,float partialTicks) {
        super.extractRenderState(hyrax,state,partialTicks);
        var blend=blends.computeIfAbsent(hyrax,h->new Blend());
        float now=hyrax.tickCount+partialTicks;
        double vy=hyrax.getDeltaMovement().y;
        boolean air=!hyrax.onGround()&&!hyrax.isInWater()&&Math.abs(vy)>.03;
        if(air&&!blend.wasAir) blend.rise=(float)Math.max(.1,vy);
        if(!air&&blend.wasAir) blend.landedAt=now;
        blend.wasAir=air;
        var target=pose(hyrax.work(),air,state.walkAnimationSpeed);
        blend.ease(target,now);
        System.arraycopy(blend.weight,0,state.weight,0,state.weight.length);
        state.pose=target;
        state.hop=air?hopPhase(vy,blend.rise):.8F+.2F*Math.clamp((now-blend.landedAt)/LANDING_TICKS,0F,1F);
        state.flare=hyrax.flare();
        state.male=hyrax.male();
        state.individual=hyrax.individual();
    }

    /** The mapping from the animal's contract to the render state, pure (the tests and the studio call it). */
    public static void fill(RockHyraxRenderState s,Pose pose,float flare,boolean male,float individual) {
        s.set(pose);
        s.flare=Math.clamp(flare,0F,1F);
        s.male=male;
        s.individual=individual;
    }
}
