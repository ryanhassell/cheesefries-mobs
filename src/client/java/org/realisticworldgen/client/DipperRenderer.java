package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.Dipper;
import org.realisticworldgen.fabric.fauna.DipperContent;
import org.realisticworldgen.fabric.fauna.PerchBird;

/** PF-W1I. Draws a dipper with the judge-passed look A, exactly ({@link DipperModel}): {@code textures/entity/dipper/adult.png} and
 *  {@code chick.png}, both byte for byte the frozen PNGs. The nestling is a layer of its own at true size (the entity's hitbox is half), so no age
 *  scale is applied here. The renderer copies the animal's render contract into a {@link DipperRenderState} and nothing else; the pure part is
 *  {@link #fill}. */
public final class DipperRenderer extends AgeableMobRenderer<Dipper,DipperRenderState,DipperModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"dipper"),"main");
    public static final ModelLayerLocation CHICK_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"dipper"),"chick");
    public static final Identifier ADULT=skin("adult"),CHICK=skin("chick");
    public static final float SHADOW=.06F;
    /** One cycle of the wingbeat every this many ticks. */
    static final float BEAT_TICKS=4F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/dipper/"+name+".png");
    }
    /** The skin of one bird: a nestling's, else the adult's. */
    public static Identifier texture(boolean baby) {return baby?CHICK:ADULT;}

    public DipperRenderer(EntityRendererProvider.Context context) {
        super(context,new DipperModel(context.bakeLayer(LAYER),false),new DipperModel(context.bakeLayer(CHICK_LAYER),true),SHADOW);
    }

    /** The instantaneous pose. The client carries the flight blend across a change of phase below. */
    public static void fill(DipperRenderState s,boolean aloft,float under,float bob,PerchBird.Act act,int actTicks,float partial,
                            boolean singing,float launch,float land,boolean baby,boolean begging,float walkSpeed,float ageInTicks,float individual) {
        s.fly=aloft&&under<=0F?KingfisherRenderer.flyBlend(aloft,launch,land):0F;
        s.under=Math.clamp(under,0F,1F);
        s.probe=0;
        s.bob=bob>0F?Math.clamp(bob,0F,1F):-1F;
        s.sing=act==PerchBird.Act.SING?Math.clamp((actTicks+partial)/PerchBird.Act.SING.ticks,0F,1F)
                :singing?Mth.frac(ageInTicks/PerchBird.Act.SING.ticks):-1F;
        s.moving=aloft?0F:Math.clamp(walkSpeed*2.5F,0F,1F);
        s.beat=Mth.frac(ageInTicks/BEAT_TICKS);
        s.chick=baby?1F:0F;
        s.beg=baby&&begging?1F:0F;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(DipperRenderState state) {return texture(state.isBaby);}
    @Override public DipperRenderState createRenderState() {return new DipperRenderState();}
    @Override public void extractRenderState(Dipper entity,DipperRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        boolean aloft=entity.flightPhase()!=BirdFlight.Phase.GROUNDED;
        fill(state,aloft,entity.under(),entity.bob(partialTicks),entity.perchAct(),entity.actTicks(),partialTicks,entity.display()>0F,
                entity.motion.launch(partialTicks),entity.motion.land(partialTicks),entity.isBaby(),entity.beg(),state.walkAnimationSpeed,
                state.ageInTicks,MobAnimations.individual(entity.getUUID()));
        settle(state,entity.crossing(),partialTicks);
        state.probe=entity.probe(partialTicks);
    }

    // The bed probe requires fully planted feet, even if an update skipped the descent.
    static void settle(DipperRenderState state,Dipper.Crossing crossing,float partial) {
        if(!state.isBaby&&crossing!=null&&state.under<1)
            state.fly=KingfisherRenderer.flyBlend(true,crossing.launch(partial),0);
    }

    /** The registrations of the install: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,DipperModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CHICK_LAYER,DipperModel::createChickLayer);
        EntityRenderers.register(ENTITY_RENDERER,DipperContent.DIPPER,DipperRenderer::new);
    }
}
