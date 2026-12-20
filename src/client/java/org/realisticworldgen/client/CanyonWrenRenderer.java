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
import org.realisticworldgen.fabric.fauna.CanyonWren;
import org.realisticworldgen.fabric.fauna.PerchBird;

/** SF2-52. Draws a canyon wren with the picked look A, exactly ({@link CanyonWrenModel}): the one rufous skin with the white bib, and the
 *  chick's (fluffier and plainer, drawn at the baby scale with the head scaled up). The renderer copies the animal's render contract
 *  into a {@link CanyonWrenRenderState} and nothing else; the pure parts are {@link #fill} and {@link #texture}. A bird on a rock face
 *  casts no shadow: it is not over the ground. */
public final class CanyonWrenRenderer extends MobRenderer<CanyonWren,CanyonWrenRenderState,CanyonWrenModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"canyon_wren"),"main");
    public static final Identifier ADULT=skin("adult"),CHICK=skin("chick");
    static final float SHADOW=.06F;
    /** One cycle of the wingbeat every this many ticks (a wren's wings are a blur), and one two-hops-and-a-pause cycle per this much walk. */
    static final float BEAT_TICKS=4F,HOP_WALK=18F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/canyon_wren/"+name+".png");
    }
    /** The skin of one bird: a chick's, else the adult's. */
    public static Identifier texture(boolean baby) {return baby?CHICK:ADULT;}

    public CanyonWrenRenderer(EntityRendererProvider.Context context) {
        super(context,new CanyonWrenModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(CanyonWrenRenderState s,boolean aloft,float cling,float hop,float probe,float bob,PerchBird.Act act,int actTicks,
                            float partial,boolean singing,float launch,float land,boolean crouching,boolean baby,boolean begging,
                            float walkSpeed,float walkPos,float ageInTicks,float individual) {
        s.fly=KingfisherRenderer.flyBlend(aloft,launch,land);
        s.cling=aloft?0F:Math.clamp(cling,0F,1F);
        s.hop=Math.clamp(hop,0F,1F);
        s.probe=Math.clamp(probe,0F,1F);
        s.bob=bob>0F?Math.clamp(bob,0F,1F):-1F;
        s.sing=act==PerchBird.Act.SING?Math.clamp((actTicks+partial)/PerchBird.Act.SING.ticks,0F,1F)
                :singing?Mth.frac(ageInTicks/PerchBird.Act.SING.ticks):-1F;
        s.preen=act==PerchBird.Act.PREEN?Math.clamp((actTicks+partial)/PerchBird.Act.PREEN.ticks,0F,1F):-1F;
        s.moving=s.cling>.5F||aloft?0F:Math.clamp(walkSpeed*2.5F,0F,1F);
        s.hopPhase=Mth.frac(walkPos/HOP_WALK);
        s.crouch=crouching?1F:0F;
        s.beat=Mth.frac(ageInTicks/BEAT_TICKS);
        s.launch=launch;
        s.land=land;
        s.chick=baby?1F:0F;
        s.beg=baby&&begging?1F:0F;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(CanyonWrenRenderState state) {return texture(state.isBaby);}

    @Override public CanyonWrenRenderState createRenderState() {return new CanyonWrenRenderState();}
    @Override public void extractRenderState(CanyonWren entity,CanyonWrenRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        boolean aloft=entity.flightPhase()!=BirdFlight.Phase.GROUNDED;
        fill(state,aloft,entity.cling(),entity.hop(partialTicks),entity.probe(partialTicks),entity.bob(partialTicks),entity.perchAct(),
                entity.actTicks(),partialTicks,entity.display()>0F,entity.motion.launch(partialTicks),entity.motion.land(partialTicks),
                entity.crouching(),entity.isBaby(),entity.beg(),state.walkAnimationSpeed,state.walkAnimationPos,state.ageInTicks,
                MobAnimations.individual(entity.getUUID()));
        // No shadow on the rock: a shadow is cast on the ground under an animal, and a bird on a wall is not over it.
        if(state.cling>.5F) state.shadowRadius=0;
    }

    /** A chick is drawn at the BABY SCALE the game gives every young mob: the model already draws a chick's proportions. */
    @Override protected void scale(CanyonWrenRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override protected float getShadowRadius(CanyonWrenRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?state.ageScale:1F);
    }
}
