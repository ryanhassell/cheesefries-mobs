package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.Kingfisher;
import org.realisticworldgen.fabric.fauna.PerchBird;

/** SF2-52. Draws a kingfisher with the picked look B built on the woodpecker ({@link KingfisherModel}): the male's skin, the
 *  female's (orange lower mandible) and the chick's (fluffier and plainer, drawn at the baby scale with the head scaled up). The
 *  renderer copies the animal's render contract into a {@link KingfisherRenderState} and nothing else; the pure part is
 *  {@link #fill}, and the skin choice is {@link #texture}. A bird in its burrow is not drawn. */
public final class KingfisherRenderer extends MobRenderer<Kingfisher,KingfisherRenderState,KingfisherModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"kingfisher"),"main");
    public static final Identifier MALE=skin("male"),FEMALE=skin("female"),CHICK=skin("chick");
    static final float SHADOW=.12F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/kingfisher/"+name+".png");
    }
    /** The skin of one bird: a chick's, else the male's or the female's. */
    public static Identifier texture(boolean baby,boolean male) {return baby?CHICK:male?MALE:FEMALE;}

    public KingfisherRenderer(EntityRendererProvider.Context context) {
        super(context,new KingfisherModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** How far it is flying: the take-off eases in after the crouch, the landing eases out after touchdown. */
    public static float flyBlend(boolean aloft,float launch,float land) {
        if(aloft) {
            if(launch>0&&launch<1) {
                float k=Mth.clamp((launch-.25F)/.40F,0F,1F);
                return k*k*(3-2*k);
            }
            return 1F;
        }
        return Mth.clamp(land,0F,1F);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(KingfisherRenderState s,boolean aloft,float hover,float plunge,boolean carrying,float beat,float bob,
                            PerchBird.Act act,int actTicks,float partial,boolean crouching,float launch,float land,boolean baby,
                            boolean begging,float individual) {
        s.hover=Mth.clamp(hover,0F,1F);
        s.plunge=Mth.clamp(plunge,0F,1F);
        s.fly=flyBlend(aloft||s.hover>0||s.plunge>0,launch,land);
        s.carry=carrying?1F:0F;
        s.beating=carrying&&beat>.001F?1F:0F;
        s.swing=Mth.clamp(beat,0F,1F);
        s.bob=Mth.clamp(bob,0F,1F);
        s.preen=act==PerchBird.Act.PREEN?Mth.clamp((actTicks+partial)/PerchBird.Act.PREEN.ticks,0F,1F):-1F;
        s.crouch=crouching?1F:0F;
        s.launch=launch;
        s.land=land;
        s.chick=baby?1F:0F;
        s.beg=begging?1F:0F;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(KingfisherRenderState state) {
        return texture(state.isBaby,state.male);
    }

    @Override public KingfisherRenderState createRenderState() {return new KingfisherRenderState();}
    @Override public void extractRenderState(Kingfisher entity,KingfisherRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        boolean aloft=entity.flightPhase()!=BirdFlight.Phase.GROUNDED||entity.hovering();
        fill(state,aloft,entity.hover(partialTicks),entity.plunge(partialTicks),entity.carrying(),entity.beat(partialTicks),
                entity.bob(partialTicks),entity.perchAct(),entity.actTicks(),partialTicks,entity.crouching(),
                entity.motion.launch(partialTicks),entity.motion.land(partialTicks),entity.isBaby(),entity.beg(),
                MobAnimations.individual(entity.getUUID()));
        state.male=entity.male();
        if(entity.inBurrow()) state.isInvisible=true;
    }

    /** A chick is drawn at the BABY SCALE the game gives every young mob: the model already draws a chick's proportions. */
    @Override protected void scale(KingfisherRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override protected float getShadowRadius(KingfisherRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?state.ageScale:1F);
    }
}
