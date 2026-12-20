package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Exercise Minecraft's final shadow hook without opening a client or loading a world. */
class SquirrelOtterShadowTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    static EntityRendererProvider.Context context() {
        return new EntityRendererProvider.Context(null, null, null, null, null, null, null, null, null, null, null) {
            @Override public ModelPart bakeLayer(ModelLayerLocation layer) {
                if (layer.equals(SquirrelRenderer.LAYER)) return SquirrelModel.createBodyLayer().bakeRoot();
                if (layer.equals(SeaOtterRenderer.LAYER)) return SeaOtterModel.createBodyLayer().bakeRoot();
                if (layer.equals(SeaOtterRenderer.PUP_LAYER)) return SeaOtterModel.createPupLayer().bakeRoot();
                throw new AssertionError(layer);
            }
        };
    }

    // EntityRenderer.extractShadow calls this protected method after extractRenderState.
    private static float radius(EntityRenderer<?, ?> renderer, EntityRenderState state) throws ReflectiveOperationException {
        var hook = EntityRenderer.class.getDeclaredMethod("getShadowRadius", EntityRenderState.class);
        hook.setAccessible(true);
        return (float) hook.invoke(renderer, state);
    }

    @Test void squirrelLosesGroundShadowOnlyOnBarkOrInDen() throws ReflectiveOperationException {
        var renderer = new SquirrelRenderer(context());
        var state = renderer.createRenderState();
        state.scale = 1;
        state.ageScale = 1;
        state.bark = state.den = .5F;
        assertEquals(.22F, radius(renderer, state));
        state.bark = .51F;
        assertEquals(0F, radius(renderer, state));
        state.bark = 0;
        state.den = 1;
        assertEquals(0F, radius(renderer, state));
        state.den = 0;
        state.ageScale = .5F;
        assertEquals(.11F, radius(renderer, state));
    }

    @Test void pupShadowScalesOnceWithAgeAndRetainsEntityScale() throws ReflectiveOperationException {
        var renderer = new SeaOtterRenderer(context());
        var state = renderer.createRenderState();
        state.scale = 1;
        state.ageScale = 1;
        assertEquals(.5F, radius(renderer, state));
        state.isBaby = true;
        state.ageScale = .5F;
        assertEquals(.25F, radius(renderer, state));
        state.scale = 1.5F;
        assertEquals(.375F, radius(renderer, state));
    }
}
