package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.Platypus;
import org.realisticworldgen.fabric.RealisticWorldgen;

public final class PlatypusRenderer extends MobRenderer<Platypus, PlatypusRenderer.State, PlatypusModel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "platypus"), "main");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "textures/entity/platypus.png");

    static final class State extends LivingEntityRenderState {
        boolean swimming, probing, chewing;
        float steering, phase;
    }

    public PlatypusRenderer(EntityRendererProvider.Context context) {
        super(context, new PlatypusModel(context.bakeLayer(LAYER)), .25F);
    }

    @Override public State createRenderState() { return new State(); }
    @Override public Identifier getTextureLocation(State state) { return TEXTURE; }
    @Override public void extractRenderState(Platypus entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.swimming = entity.isInWater();
        state.probing = entity.probing();
        state.chewing = entity.chewing();
        state.phase = (entity.getId() & 15) * .53F;
        state.steering = Math.clamp(Mth.wrapDegrees(state.yRot - state.bodyRot) * Mth.DEG_TO_RAD, -.42F, .42F);
    }
}
