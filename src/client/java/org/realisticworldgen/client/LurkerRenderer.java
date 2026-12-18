package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mercury.QuicksilverLurker;

public final class LurkerRenderer extends MobRenderer<QuicksilverLurker, LurkerRenderer.State, LurkerModel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "quicksilver_lurker"), "main");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            RealisticWorldgen.ID, "textures/entity/quicksilver_lurker.png");

    static final class State extends LivingEntityRenderState {
        float swing;
        float phase;
    }

    public LurkerRenderer(EntityRendererProvider.Context context) {
        super(context, new LurkerModel(context.bakeLayer(LAYER)), .36F);
    }

    @Override public State createRenderState() { return new State(); }
    @Override public Identifier getTextureLocation(State state) { return TEXTURE; }

    @Override public void extractRenderState(QuicksilverLurker entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.swing = entity.getSwingAnimation(partialTicks);
        state.phase = (entity.getId() & 31) * .77F;
    }
}
