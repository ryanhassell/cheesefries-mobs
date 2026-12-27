package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.sled.Sled;
import org.realisticworldgen.fabric.sled.SledContent;

import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;

/** Rigid sleds share the same ground origin and forward axis. */
final class SledClient {
    private SledClient() {}

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(new SledTravel()::tick);
        register(SledContent.DOG_SLED, "dog_sled");
        register(SledContent.REINDEER_SLEIGH, "reindeer_sleigh");
    }

    private static void register(EntityType<Sled> type, String name) {
        var layer = new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, name), "main");
        var skin = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "textures/entity/" + name + ".png");
        ModelLayerRegistry.registerModelLayer(layer, () -> StudioRig.bake(StudioRig.read(name)));
        EntityRenderers.register(ENTITY_RENDERER, type, context -> new Renderer(context, layer, skin));
    }

    static void place(PoseStack pose, float yaw) {
        // StudioRig bakes its floor at Y=24, with the tow bar toward -Z.
        pose.rotateDegrees(Axis.YP, 180F - yaw);
        pose.scale(-1F, -1F, 1F);
        pose.translate(0F, -24F / 16F, 0F);
    }

    private static final class State extends EntityRenderState {
        float yaw;
    }

    private static final class Renderer extends EntityRenderer<Sled, State> {
        private final Model.Simple model;
        private final Identifier skin;

        Renderer(EntityRendererProvider.Context context, ModelLayerLocation layer, Identifier skin) {
            super(context);
            this.skin = skin;
            model = new Model.Simple(context.bakeLayer(layer), RenderTypes::entityCutoutCull);
            shadowRadius = .65F;
        }

        @Override public State createRenderState() { return new State(); }

        @Override public void extractRenderState(Sled sled, State state, float partialTick) {
            super.extractRenderState(sled, state, partialTick);
            state.yaw = sled.getYRot(partialTick);
        }

        @Override protected AABB getBoundingBoxForCulling(Sled sled, float partialTick) {
            var box = super.getBoundingBoxForCulling(sled, partialTick);
            // Rotating runners sweep under 22 units, grip tops at 21. Vanilla adds another half block.
            double side = Math.max(0, 22.0 / 16 - .5 - box.getXsize() * .5);
            double up = Math.max(0, 21.0 / 16 - .5 - box.getYsize());
            return side == 0 && up == 0 ? box : box.inflate(side, up, side);
        }

        @Override public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
            if (!state.isInvisible) {
                pose.pushPose();
                place(pose, state.yaw);
                nodes.submitModel(model, Unit.INSTANCE, pose, skin, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
                pose.popPose();
            }
            super.submit(state, pose, nodes, camera);
        }
    }
}
