package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Saiga;
import org.realisticworldgen.fabric.fauna.SaigaCoat;
import org.realisticworldgen.fabric.fauna.SaigaContent;

/** BIG FAUNA BF-I5. Draws the saiga with the picked look B ({@link SaigaModel}): the summer skin {@code saiga.png} and the lamb's own
 *  {@code saiga_young.png} are byte for byte the picked PNGs; the winter coat {@code saiga_winter.png} is the same typed grids under a
 *  palette of its own (the pick's palette card: "the white winter coat is a palette on these grids, at install"). The lamb's size is in its
 *  layer (true size), so no age scale is applied here. */
public final class SaigaRenderer extends AgeableMobRenderer<Saiga,SaigaRenderState,SaigaModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"saiga"),"main");
    public static final ModelLayerLocation LAMB_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"saiga"),"lamb");
    public static final Identifier SUMMER=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/saiga/saiga.png"),
            WINTER=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/saiga/saiga_winter.png"),
            LAMB=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/saiga/saiga_young.png");
    public static final float SHADOW=.4F;

    public SaigaRenderer(EntityRendererProvider.Context context) {
        super(context,new SaigaModel(context.bakeLayer(LAYER)),new SaigaModel(context.bakeLayer(LAMB_LAYER)),SHADOW);
    }

    /** Which skin: the lamb's own (one coat), else the adult's coat by season. Pure. */
    public static Identifier skin(boolean baby,SaigaCoat coat) {return baby?LAMB:coat==SaigaCoat.WINTER?WINTER:SUMMER;}

    @Override public Identifier getTextureLocation(SaigaRenderState state) {return skin(state.isBaby,state.coat);}
    @Override public SaigaRenderState createRenderState() {return new SaigaRenderState();}
    @Override public void extractRenderState(Saiga saiga,SaigaRenderState state,float partialTicks) {
        super.extractRenderState(saiga,state,partialTicks);
        state.from(saiga);
        state.lick=saiga.lick(partialTicks);
        state.saltLayers=saiga.saltLayers();
    }

    /** The one call the {@code // SLOT BF-I5} block of {@link BigFaunaClient} makes: both layers and the renderer. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,SaigaModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(LAMB_LAYER,SaigaModel::createLambLayer);
        EntityRenderers.register(ENTITY_RENDERER,SaigaContent.SAIGA,SaigaRenderer::new);
    }
}
