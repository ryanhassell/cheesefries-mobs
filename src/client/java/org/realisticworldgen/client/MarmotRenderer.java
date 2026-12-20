package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Marmot;
import org.realisticworldgen.fabric.fauna.MarmotContent;

import java.util.WeakHashMap;

/** PF-D1c. Draws the marmot with the picked look B ({@link MarmotModel}): the adult skin {@code marmot.png} and the pup's own {@code marmot_young.png}, both byte for byte the
 *  picked PNGs. The pup's size is in its layer (the pick's half boxes), so no age scale is applied here. The rise onto its haunches is eased per animal ({@link #stand}). */
public final class MarmotRenderer extends AgeableMobRenderer<Marmot,MarmotRenderState,MarmotModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"marmot"),"main");
    public static final ModelLayerLocation YOUNG_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"marmot"),"young");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/marmot/marmot.png"),
            YOUNG=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/marmot/marmot_young.png");
    public static final float SHADOW=.3F;
    /** The rise (and the drop back to four feet) takes this many ticks. */
    public static final float EASE_TICKS=8F;

    public MarmotRenderer(EntityRendererProvider.Context context) {
        super(context,new MarmotModel(context.bakeLayer(LAYER),false),new MarmotModel(context.bakeLayer(YOUNG_LAYER),true),SHADOW);
    }

    /** Which skin: the pup's own, else the adult's. Pure. */
    public static Identifier skin(boolean baby) {return baby?YOUNG:TEXTURE;}
    /** Whether the server's state is the upright one. Pure. */
    public static boolean upright(Marmot.Work work) {return work==Marmot.Work.SENTRY||work==Marmot.Work.WHISTLE;}
    /** One step of the easing, pure: {@code stand} toward the target by {@code dt} ticks. */
    public static float ease(float stand,boolean up,float dt) {
        return Math.clamp(stand+(up?1F:-1F)*Math.clamp(dt,0F,EASE_TICKS)/EASE_TICKS,0F,1F);
    }

    private final WeakHashMap<Marmot,float[]> stands=new WeakHashMap<>();

    @Override public Identifier getTextureLocation(MarmotRenderState state) {return skin(state.isBaby);}
    @Override public MarmotRenderState createRenderState() {return new MarmotRenderState();}
    @Override public void extractRenderState(Marmot marmot,MarmotRenderState state,float partialTicks) {
        super.extractRenderState(marmot,state,partialTicks);
        var memory=stands.computeIfAbsent(marmot,m->new float[]{0F,Float.NaN});
        float now=marmot.tickCount+partialTicks;
        float dt=Float.isNaN(memory[1])?EASE_TICKS:now-memory[1];
        memory[1]=now;
        memory[0]=ease(memory[0],upright(marmot.work()),dt);
        state.from(marmot,memory[0]);
    }

    /** Both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,MarmotModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(YOUNG_LAYER,MarmotModel::createYoungLayer);
        EntityRenderers.register(ENTITY_RENDERER,MarmotContent.MARMOT,MarmotRenderer::new);
    }
}
