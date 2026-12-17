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

/** VU-F1. Draws a blind squat lobster with {@link SquatLobsterModel} in the working skin
 *  the skin of its colour variant ({@code textures/entity/squat_lobster/<ivory|pearl|banded>.png}). The renderer copies the
 *  animal's variant and eased contract ({@link SquatLobster#freeze}, {@link SquatLobster#scatter}) into the render state and
 *  nothing else; the crawl is the game's own walk animation. */
public final class SquatLobsterRenderer extends MobRenderer<SquatLobster,SquatLobsterRenderState,SquatLobsterModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"squat_lobster"),"main");
    /** The skin of a variant (its synced ordinal; out of range is the ivory, as the entity's own {@code byId} does). */
    public static Identifier texture(int variant) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,SquatLobsterVariant.byId(variant).skinPath());
    }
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
