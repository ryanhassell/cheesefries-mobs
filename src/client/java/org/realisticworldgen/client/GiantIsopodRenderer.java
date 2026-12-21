package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.GiantIsopod;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R293. Draws a giant isopod with its model and its authored skin. The curl is eased on the client -- shutting faster
 *  than it opens, because it does -- and the feeding phase comes straight from the goal, so a bite lands on the tick
 *  the server says it lands on. */
public final class GiantIsopodRenderer extends MobRenderer<GiantIsopod,GiantIsopodRenderState,GiantIsopodModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"giant_isopod"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/giant_isopod.png");
    public GiantIsopodRenderer(EntityRendererProvider.Context context) {
        super(context,new GiantIsopodModel(context.bakeLayer(LAYER)),.35F);
    }
    @Override public Identifier getTextureLocation(GiantIsopodRenderState state) {return TEXTURE;}
    @Override public GiantIsopodRenderState createRenderState() {return new GiantIsopodRenderState();}
    @Override public void extractRenderState(GiantIsopod entity,GiantIsopodRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
        state.curled=Mth.lerp(partialTicks,entity.curledO,entity.curled);
        state.gather=entity.gathering()?entity.phase():0;
        state.probeRight=entity.probing(true,partialTicks);
        state.probeLeft=entity.probing(false,partialTicks);
    }
}
