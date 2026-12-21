package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Vicuna;

/** MORE FAUNA MF-I10. Draws a vicuna with the picked look A ({@link VicunaModel}) in one of three skins on one rig: the full coat
 *  ({@code vicuna.png}), the shorn coat ({@code vicuna_shorn.png}, a skin flag and not a state) and the cria's own ({@code vicuna_cria.png}).
 *  An {@link AgeableMobRenderer}: a cria is its own build (head 1.3 times, legs .95, the deviation the design accepts), drawn at scale 1.
 *  The render contract is read here and nowhere else: the synced pose, the shorn flag, the sex and the UUID's individual. */
public final class VicunaRenderer extends AgeableMobRenderer<Vicuna,VicunaRenderState,VicunaModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"vicuna"),"main");
    public static final ModelLayerLocation CRIA_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"vicuna"),"cria");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/vicuna/vicuna.png"),
            SHORN=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/vicuna/vicuna_shorn.png"),
            CRIA=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/vicuna/vicuna_cria.png");
    public static final float SHADOW=.45F;

    public VicunaRenderer(EntityRendererProvider.Context context) {
        super(context,new VicunaModel(context.bakeLayer(LAYER),false),new VicunaModel(context.bakeLayer(CRIA_LAYER),true),SHADOW);
    }

    /** Which skin: the cria's own, else the shorn coat, else the full one. Pure. */
    public static Identifier skin(boolean baby,boolean shorn) {return baby?CRIA:shorn?SHORN:TEXTURE;}

    @Override public Identifier getTextureLocation(VicunaRenderState state) {return skin(state.isBaby,state.shorn);}
    @Override public VicunaRenderState createRenderState() {return new VicunaRenderState();}
    @Override public void extractRenderState(Vicuna vicuna,VicunaRenderState state,float partialTicks) {
        super.extractRenderState(vicuna,state,partialTicks);
        state.pose=VicunaRenderState.Pose.valueOf(vicuna.work().name());
        state.shorn=vicuna.shorn();
        state.male=vicuna.male();
        state.individual=vicuna.individual();
        state.lick=vicuna.lick(partialTicks);
        state.saltLayers=vicuna.saltLayers();
    }

    /** The model layers of the two builds: called by the {@code // SLOT MF-I10} block of {@link MoreFaunaClient}. */
    public static void layers() {
        ModelLayerRegistry.registerModelLayer(LAYER,VicunaModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(CRIA_LAYER,VicunaModel::createCriaLayer);
    }
}
