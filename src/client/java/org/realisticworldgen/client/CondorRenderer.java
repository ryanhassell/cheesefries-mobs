package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.Condor;
import org.realisticworldgen.fabric.fauna.CondorContent;
import org.realisticworldgen.fabric.fauna.PerchBird;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** BIG FAUNA BF-I9. Draws the Andean condor with the picked look A ({@link CondorModel}) in the picked skin, byte for byte ({@code andean_condor.png}). A plain
 *  {@link MobRenderer}: no young exists (the entity has no chick), a baby by command is drawn at the game's baby scale as every bird here is. The render state's
 *  pose is chosen from the entity's contract by the pure {@link #pose}, and {@link #fill} is the whole mapping from that contract to {@link CondorRenderState}. */
public final class CondorRenderer extends MobRenderer<Condor,CondorRenderState,CondorModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"andean_condor"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/andean_condor/andean_condor.png");
    public static final float SHADOW=.4F;

    public CondorRenderer(EntityRendererProvider.Context context) {
        super(context,new CondorModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** Which pose, from what the server decided ({@code work}), the base's flight phase and perch state, and the client's own speed and launch/land clocks. Pure.
     *  The server's soar states win; the base's own flight (a flight to a roost or to meat) is drawn as a climb, a glide and an arrival; on the ground a feed, a settling
     *  after touchdown, a walk, a preen, a perch (on a rock) or an idle stand. */
    public static CondorRenderState.Pose pose(Condor.Work work,BirdFlight.Phase phase,float launch,float land,boolean perched,PerchBird.Act act,float speed,float feed) {
        boolean launching=launch>0&&launch<1;
        switch(work) {
            case TAKE_OFF: return launching?CondorRenderState.Pose.TAKE_OFF:CondorRenderState.Pose.FLAP;
            case FLAP: return CondorRenderState.Pose.FLAP;
            case GLIDE: return CondorRenderState.Pose.GLIDE;
            case RIDGE: case THERMAL: return CondorRenderState.Pose.SOAR;
            case HOP: return CondorRenderState.Pose.HOP;
            default: break;
        }
        if(launching) return CondorRenderState.Pose.TAKE_OFF;
        switch(phase) {
            case CLIMB: return CondorRenderState.Pose.FLAP;
            case CRUISE: return CondorRenderState.Pose.GLIDE;
            case DESCEND: return CondorRenderState.Pose.LAND;
            default: break;
        }
        if(land>.02F) return CondorRenderState.Pose.LAND;
        if(feed>.01F) return CondorRenderState.Pose.FEED;
        if(speed>.05F) return CondorRenderState.Pose.WALK;
        if(act==PerchBird.Act.PREEN) return CondorRenderState.Pose.PREEN;
        return perched?CondorRenderState.Pose.PERCH:CondorRenderState.Pose.IDLE;
    }

    /** THE ARRIVAL IS DRAWN UNTIL THE SETTLED POSE HAS TAKEN OVER: land falls to nothing a few ticks after a touchdown that came early (from .3, four ticks), well before ground
     *  reaches 1, and a standing pose chosen then would jump the rest of the way. So a bird that would stand (perch or idle) is still drawn landing while ground is under 1. Pure. */
    public static CondorRenderState.Pose settle(CondorRenderState.Pose pose,float ground) {
        return ground<1F&&(pose==CondorRenderState.Pose.PERCH||pose==CondorRenderState.Pose.IDLE)?CondorRenderState.Pose.LAND:pose;
    }

    /** The whole mapping from the animal's contract to the model's state. Pure. */
    public static void fill(CondorRenderState s,Condor.Work work,BirdFlight.Phase phase,float launch,float land,boolean perched,PerchBird.Act act,int actTicks,float partial,
                            MobBehaviour.Doing doing,float doingPhase,float bank,float individual) {
        float feed=doing==MobBehaviour.Doing.SCAVENGE?smooth(doingPhase,0F,.35F):0F;
        s.launch=launch;s.land=land;s.bank=Math.clamp(bank,-1F,1F);s.feed=feed;s.individual=individual;
        s.aloft=phase!=BirdFlight.Phase.GROUNDED||work.ordinal()>=Condor.Work.TAKE_OFF.ordinal();
        s.preen=act==PerchBird.Act.PREEN?Math.clamp((actTicks+partial)/PerchBird.Act.PREEN.ticks,0F,1F):-1F;
        s.pose=pose(work,phase,launch,land,perched,act,s.walkAnimationSpeed,feed);
        s.sun=act==PerchBird.Act.STRETCH&&doing==MobBehaviour.Doing.IDLE&&!s.isBaby&&land==0&&launch==0
                &&(s.pose==CondorRenderState.Pose.IDLE||s.pose==CondorRenderState.Pose.PERCH)
                ?Math.clamp((actTicks+partial)/PerchBird.Act.STRETCH.ticks,0F,1F):0;
    }

    private static float smooth(float x,float a,float b) {
        float k=Math.clamp((x-a)/(b-a),0F,1F);
        return k*k*(3-2*k);
    }

    @Override public Identifier getTextureLocation(CondorRenderState state) {return TEXTURE;}
    @Override public CondorRenderState createRenderState() {return new CondorRenderState();}
    @Override public void extractRenderState(Condor condor,CondorRenderState state,float partialTicks) {
        super.extractRenderState(condor,state,partialTicks);
        fill(state,condor.work(),condor.flightPhase(),condor.motion.launch(partialTicks),condor.motion.land(partialTicks),condor.perched(),condor.perchAct(),
                condor.actTicks(),partialTicks,condor.doing(),condor.doingPhase(),condor.bank(),MobAnimations.individual(condor.getUUID()));
        state.ground=condor.motion.ground(partialTicks);
        // until the base's clock has ticked on the ground (ground still 0) the latch is the last flight's: the arrival is where land is now
        state.touchdown=state.ground<=0F?state.land:condor.motion.touchdown;
        state.pose=settle(state.pose,state.ground);
    }

    /** A condor that is a baby (by command) is drawn at the game's baby scale. */
    @Override protected void scale(CondorRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }

    /** The one call the {@code // SLOT BF-I9} block of {@link BigFaunaClient} makes: the layer and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,CondorModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,CondorContent.CONDOR,CondorRenderer::new);
    }
}
