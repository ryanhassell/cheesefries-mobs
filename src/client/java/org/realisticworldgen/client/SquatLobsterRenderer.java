package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.SquatLobster;
import org.realisticworldgen.fabric.fauna.SquatLobsterVariant;

/** Blind squat lobster. Use the documented ivory skin while retaining historic save data. */
public final class SquatLobsterRenderer extends MobRenderer<SquatLobster,SquatLobsterRenderState,SquatLobsterModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"squat_lobster"),"main");
    private static final Identifier IVORY = Identifier.fromNamespaceAndPath(
            RealisticWorldgen.ID, SquatLobsterVariant.IVORY.skinPath());

    /** Retired bucket IDs are still readable. They all represent the same cave species. */
    public static Identifier texture(int variant) {return IVORY;}

    static final float SHADOW=.1F;

    public SquatLobsterRenderer(EntityRendererProvider.Context context) {
        super(context,new SquatLobsterModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(SquatLobsterRenderState state,int variant,float freeze,float scatter,float individual) {
        state.variant=variant;state.freeze=freeze;state.scatter=scatter;state.individual=individual;
    }

    @Override public Identifier getTextureLocation(SquatLobsterRenderState state) {return texture(state.variant);}
    @Override public SquatLobsterRenderState createRenderState() {return new SquatLobsterRenderState();}
    @Override public void extractRenderState(SquatLobster entity,SquatLobsterRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.variant().id(),Mth.lerp(partialTicks,entity.freezeO,entity.freeze),Mth.lerp(partialTicks,entity.scatterO,entity.scatter),
                MobAnimations.individual(entity.getUUID()));
    }
}
