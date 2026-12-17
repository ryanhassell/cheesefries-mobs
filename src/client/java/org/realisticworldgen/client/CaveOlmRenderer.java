package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.CaveOlm;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** R292. Draws a cave olm with its model and its authored skin. The stir is eased on the client so the animal lifts
 *  off the floor over about a second; the take is NOT eased, because it comes from the goal and has to land on the
 *  tick the server says it lands on. */
public final class CaveOlmRenderer extends MobRenderer<CaveOlm,CaveOlmRenderState,CaveOlmModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"cave_olm"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/cave_olm.png");
    public CaveOlmRenderer(EntityRendererProvider.Context context) {
        super(context,new CaveOlmModel(context.bakeLayer(LAYER)),.3F);
    }
    @Override public Identifier getTextureLocation(CaveOlmRenderState state) {return TEXTURE;}
    @Override public CaveOlmRenderState createRenderState() {return new CaveOlmRenderState();}
    @Override public void extractRenderState(CaveOlm entity,CaveOlmRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
        state.stir=Mth.lerp(partialTicks,entity.stirO,entity.stir);
        state.take=entity.doing()==MobBehaviour.Doing.FISH?entity.phase():0;
    }
}
