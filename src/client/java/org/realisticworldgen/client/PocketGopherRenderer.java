package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.PocketGopher;

/** PROSPECTING FAUNA 2 (PF-D2c). Draws the pocket gopher (look A, {@link PocketGopherModel}) in its one skin {@code textures/entity/pocket_gopher/pocket_gopher.png}
 *  (32 x 32), scale 1.0, no shadow (it is under the mound). The renderer copies the animal's render contract into a {@link PocketGopherRenderState}. */
public final class PocketGopherRenderer extends MobRenderer<PocketGopher,PocketGopherRenderState,PocketGopherModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"pocket_gopher"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/pocket_gopher/pocket_gopher.png");

    public PocketGopherRenderer(EntityRendererProvider.Context context) {
        super(context,new PocketGopherModel(context.bakeLayer(LAYER)),0F);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(PocketGopherRenderState state,float surface,float push,float retreat,float individual) {
        state.surface=surface;state.push=push;state.retreat=retreat;state.individual=individual;
    }

    @Override public Identifier getTextureLocation(PocketGopherRenderState state) {return TEXTURE;}
    @Override public PocketGopherRenderState createRenderState() {return new PocketGopherRenderState();}
    @Override public void extractRenderState(PocketGopher entity,PocketGopherRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.surface(),entity.push(),entity.retreat(),MobAnimations.individual(entity.getUUID()));
    }
}
