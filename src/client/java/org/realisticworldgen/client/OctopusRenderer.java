package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Octopus;

/** SMALL FAUNA 2.23 (SF2-57). Draws an octopus with the picked look ({@link OctopusModel}, look B r2) in the skin of its colour
 *  state: CALM red-brown, PALE white, DARK red or SANDY, four 64 x 52 skins of one layout under {@code textures/entity/octopus/}.
 *  The skin is chosen by the state alone ({@link Octopus#skin()}), whole, with no blend. Scale 1.0, shadow .5 (the model, arms
 *  spread, is about 1.2 blocks across; the hit box stays .8 x .5).
 *
 *  The mapping ({@link #fill}, pure, so it is tested without an entity): the entity's {@code crawl} is blocks walked times
 *  {@link Octopus#CRAWL_PER_BLOCK}; a gait cycle covers {@link OctopusModel#STRIDE} model units of ground, so the arm phase is
 *  blocks walked times 16 / STRIDE and a planted tip never skates. How fast it is crawling is the render state's walk speed. The
 *  jet is the entity's progress through one jet (0..1): it is {@code jetPhase} as it stands and {@code jetting} is that progress
 *  gated in and out over the first and last eighth, so the arms bundle and unbundle without a pop. */
public final class OctopusRenderer extends MobRenderer<Octopus,OctopusRenderState,OctopusModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"octopus"),"main");
    private static final Identifier[] SKINS=new Identifier[Octopus.Skin.values().length];
    static {
        for(var skin:Octopus.Skin.values())
            SKINS[skin.ordinal()]=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/octopus/octopus_"+skin.name().toLowerCase()+".png");
    }
    static final float SHADOW=.5F;
    /** The render state's walk speed at which the arms are fully crawling: the walk animation speed of {@link Octopus#WALK_SPEED}. */
    static final float CRAWL_SPEED=.3F;

    /** The texture a colour state draws with (a test reads this). */
    public static Identifier skinTexture(Octopus.Skin skin) {return SKINS[skin.ordinal()];}

    public OctopusRenderer(EntityRendererProvider.Context context) {
        super(context,new OctopusModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(OctopusRenderState state,Octopus.Skin skin,float den,float crawl,float walkSpeed,float pounce,float jet,
            float reach,float individual) {
        state.skin=skin;
        state.den=Math.clamp(den,0F,1F);
        state.crawl=crawl/Octopus.CRAWL_PER_BLOCK*(16F/OctopusModel.STRIDE);
        state.walk=Math.clamp(walkSpeed/CRAWL_SPEED,0F,1F);
        state.pounce=Math.clamp(pounce,0F,1F);
        float j=Math.clamp(jet,0F,1F);
        state.jetPhase=j;
        state.jetting=Math.clamp(Math.min(j*8F,(1F-j)*8F),0F,1F);
        state.reach=Math.clamp(reach,0F,1F);
        state.individual=individual;
    }

    @Override public Identifier getTextureLocation(OctopusRenderState state) {return skinTexture(state.skin);}
    @Override public OctopusRenderState createRenderState() {return new OctopusRenderState();}
    @Override public void extractRenderState(Octopus octopus,OctopusRenderState state,float partial) {
        super.extractRenderState(octopus,state,partial);
        fill(state,octopus.skin(),octopus.den(partial),octopus.crawl(partial),state.walkAnimationSpeed,octopus.pounce(partial),
                octopus.jet(partial),octopus.reach(partial),octopus.individual());
        state.brush=octopus.brush(partial);
        state.sweep=state.brush==0?0:octopus.sweep(partial);
    }

    /** The one line the octopus's slot in {@link FaunaTwoClient} calls: the layer, then the renderer. */
    public static void register(EntityType<Octopus> type) {
        ModelLayerRegistry.registerModelLayer(LAYER,OctopusModel::createBodyLayer);
        // A constructor reference can be the same object on every call. Each registry entry needs its own provider.
        EntityRenderers.register(ENTITY_RENDERER,type,new EntityRendererProvider<Octopus>() {
            @Override public OctopusRenderer create(EntityRendererProvider.Context context) {
                return new OctopusRenderer(context);
            }
        });
    }
}
