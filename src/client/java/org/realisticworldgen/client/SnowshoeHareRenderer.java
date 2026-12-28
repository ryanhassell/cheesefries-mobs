package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.SnowshoeHare;
import org.realisticworldgen.planet.season.SeasonCoat;

import java.util.Map;
import java.util.WeakHashMap;

/** MF-I6. Draws the snowshoe hare (look A of the pick, {@link SnowshoeHareModel}). The coat is one whole-skin swap per
 *  {@link SeasonCoat.Coat} from the synced byte, the way {@link PtarmiganRenderer} does it; a leveret is its OWN rig (the pick's, about
 *  .64 of an adult in length) drawn at scale 1 and wears its own SUMMER or WINTER skin, and in the MOULT coat it wears the SUMMER one
 *  (the moult runs feet first, back last, and a leveret keeps its summer coat). A sleeping hare wears the same skin with the eye texel
 *  closed (a lid texel, never a part). A change of state is eased over {@link #EASE_TICKS}: the renderer keeps the state a hare left and how
 *  far across it is. {@link #fill} is the pure part. */
public final class SnowshoeHareRenderer extends AgeableMobRenderer<SnowshoeHare,SnowshoeHareRenderState,SnowshoeHareModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"snowshoe_hare"),"main");
    public static final ModelLayerLocation LEVERET_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"snowshoe_hare"),"leveret");
    /** One adult skin per {@code SeasonCoat.Coat}, in enum order; the leveret's two; the closed-eye twin of each ends in {@code _sleep}. */
    public static final String[] COATS={"snowshoe_hare","snowshoe_hare_moult","snowshoe_hare_winter"};
    public static final String LEVERET_SUMMER="snowshoe_hare_leveret",LEVERET_WINTER="snowshoe_hare_leveret_winter";
    public static final String SLEEP="_sleep";
    /** A change of state is eased over this many ticks. */
    public static final float EASE_TICKS=8F;
    /** A THUMP is two beats over this many ticks. */
    public static final float THUMP_TICKS=SnowshoeHare.THUMP_TICKS;
    static final float SHADOW=.2F;

    /** What the renderer remembers of each hare: the state it is in, the one it left and how far across it is. */
    static final class Ease {
        SnowshoeHare.State state=SnowshoeHare.State.IDLE,from=SnowshoeHare.State.IDLE;
        float mix=1F,at=Float.NaN;
        void update(SnowshoeHare.State now,float time) {
            if(at==time&&state==now) return;
            // A newly tracked hare can already be halfway through its bite.
            if(Float.isNaN(at)&&now==SnowshoeHare.State.BROWSE) state=from=now;
            boolean changed=now!=state;
            if(changed) from=state;
            state=now;
            mix=easeStep(changed,mix,Float.isNaN(at)?EASE_TICKS:Math.max(0F,time-at));
            at=time;
        }
    }
    private final Map<SnowshoeHare,Ease> eases=new WeakHashMap<>();

    public SnowshoeHareRenderer(EntityRendererProvider.Context context) {
        super(context,new SnowshoeHareModel(context.bakeLayer(LAYER),false),new SnowshoeHareModel(context.bakeLayer(LEVERET_LAYER),true),SHADOW);
    }

    /** Called from {@link MoreFaunaClient}: the two model layers. */
    public static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(LAYER,SnowshoeHareModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(LEVERET_LAYER,SnowshoeHareModel::createLeveretLayer);
    }

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/snowshoe_hare/"+name+".png");
    }

    /** The skin NAME for a coat, age and whether the eyes are shut. */
    public static String skinName(SeasonCoat.Coat coat,boolean leveret,boolean asleep) {
        String base=leveret?(coat==SeasonCoat.Coat.WINTER?LEVERET_WINTER:LEVERET_SUMMER):COATS[Math.clamp(coat.ordinal(),0,COATS.length-1)];
        return asleep?base+SLEEP:base;
    }

    public static Identifier textureFor(SeasonCoat.Coat coat,boolean leveret,boolean asleep) {return skin(skinName(coat,leveret,asleep));}

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(SnowshoeHareRenderState s,SnowshoeHare.State state,SeasonCoat.Coat coat,int jink,float individual,boolean leveret,
                            SnowshoeHare.State from,float mix,float thumpTicks) {
        s.state=state;s.coat=coat;s.jink=Math.clamp(jink,-1,1);s.individual=individual;s.leveret=leveret;
        s.from=from;s.mix=mix;
        s.phase=0F;
        if(state==SnowshoeHare.State.THUMP) {
            s.phase=Math.clamp(thumpTicks/THUMP_TICKS,0F,1F);
            // Be upright for the first strike. Leaving the alarm blends out of a planted WATCH.
            s.mix=Math.max(mix,Math.clamp(thumpTicks*.5F,0F,1F));
        }
    }

    /** One step of the easing: the new (state, from, mix) after {@code dt} ticks with the animal now in {@code target}. Pure. */
    public static float easeStep(boolean changed,float mix,float dt) {return changed?0F:Math.min(1F,mix+dt/EASE_TICKS);}

    @Override public Identifier getTextureLocation(SnowshoeHareRenderState state) {
        return textureFor(state.coat,state.leveret,state.state==SnowshoeHare.State.SLEEP);
    }
    @Override public SnowshoeHareRenderState createRenderState() {return new SnowshoeHareRenderState();}
    @Override public void extractRenderState(SnowshoeHare hare,SnowshoeHareRenderState state,float partialTicks) {
        super.extractRenderState(hare,state,partialTicks);
        state.companion.read(hare,partialTicks);
        var e=eases.computeIfAbsent(hare,h->new Ease());
        var now=hare.state();
        e.update(now,hare.tickCount+partialTicks);
        fill(state,now,hare.coat(),hare.jink(),hare.individual(),hare.isBaby(),e.from,e.mix,hare.thumpTicks(partialTicks));
    }
}
