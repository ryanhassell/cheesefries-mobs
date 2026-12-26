package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.BurrowingOwl;
import org.realisticworldgen.fabric.fauna.PerchBird;

/** SF2-53. Draws a burrowing owl with the picked look B built on the woodpecker ({@link BurrowingOwlModel}): the adult's skin and the
 *  chick's (fluffier and plainer, drawn at the baby scale with the head scaled up, bobbing just inside the burrow mouth). The renderer
 *  copies the animal's render contract into a {@link BurrowingOwlRenderState} and nothing else; the pure part is {@link #fill}, and the
 *  skin choice is {@link #texture}. A bird in its burrow is not drawn. */
public final class BurrowingOwlRenderer extends MobRenderer<BurrowingOwl,BurrowingOwlRenderState,BurrowingOwlModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"burrowing_owl"),"main");
    public static final Identifier ADULT=skin("adult"),CHICK=skin("chick");
    static final float SHADOW=.15F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/burrowing_owl/"+name+".png");
    }
    /** The skin of one bird: a chick's, else the adult's (the sexes are alike). */
    public static Identifier texture(boolean baby) {return baby?CHICK:ADULT;}

    public BurrowingOwlRenderer(EntityRendererProvider.Context context) {
        super(context,new BurrowingOwlModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** How far it is flying: the take-off eases in after the crouch, the landing eases out after touchdown. */
    public static float flyBlend(boolean aloft,float launch,float land) {
        if(aloft) {
            if(launch>0&&launch<1) {
                float k=Math.clamp((launch-.25F)/.40F,0F,1F);
                return k*k*(3-2*k);
            }
            return 1F;
        }
        return Math.clamp(land,0F,1F);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(BurrowingOwlRenderState s,boolean aloft,float hover,float drop,float bob,PerchBird.Act act,int actTicks,
                            float partial,boolean crouching,float launch,float land,boolean baby,boolean begging,float individual) {
        s.hover=Math.clamp(hover,0F,1F);
        s.drop=Math.clamp(drop,0F,1F);
        s.fly=flyBlend(aloft||s.hover>0||s.drop>0,launch,land);
        s.bob=Math.clamp(bob,0F,1F);
        float run=act.ticks>0?Math.clamp((actTicks+partial)/act.ticks,0F,1F):0F;
        s.peck=act==PerchBird.Act.PECK?run:0F;
        s.call=act==PerchBird.Act.SING?run:0F;
        s.preen=act==PerchBird.Act.PREEN?run:-1F;
        s.dust=act==PerchBird.Act.DUST&&!baby&&!aloft&&!crouching&&s.fly==0&&s.bob==0
                &&s.hover==0&&s.drop==0&&launch==0&&s.walkAnimationSpeed<.05F?run:0;
        s.crouch=crouching?1F:0F;
        s.launch=launch;
        s.land=land;
        s.chick=baby?1F:0F;
        s.beg=baby&&begging?1F:0F;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(BurrowingOwlRenderState state) {return texture(state.isBaby);}

    @Override public BurrowingOwlRenderState createRenderState() {return new BurrowingOwlRenderState();}
    @Override public void extractRenderState(BurrowingOwl entity,BurrowingOwlRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.wingClock(entity.tickCount,partialTicks);
        boolean aloft=entity.flightPhase()!=BirdFlight.Phase.GROUNDED||entity.hovering();
        fill(state,aloft,entity.hover(partialTicks),entity.drop(partialTicks),entity.bob(partialTicks),entity.perchAct(),entity.actTicks(),
                partialTicks,entity.crouching(),entity.motion.launch(partialTicks),entity.motion.land(partialTicks),entity.isBaby(),
                entity.beg(),MobAnimations.individual(entity.getUUID()));
        if(entity.inBurrow()) state.isInvisible=true;
    }

    /** A chick is drawn at the BABY SCALE the game gives every young mob: the model already draws a chick's proportions. */
    @Override protected void scale(BurrowingOwlRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
}
