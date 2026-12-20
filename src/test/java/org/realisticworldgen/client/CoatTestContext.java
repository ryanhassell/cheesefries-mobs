package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;

/** Only the requested model layers are needed for headless texture and shadow checks. */
final class CoatTestContext extends EntityRendererProvider.Context {
    CoatTestContext() {
        super(null, null, null, null, null, null, null, null, null, null, null);
    }

    @Override public ModelPart bakeLayer(ModelLayerLocation layer) {
        if (layer.equals(SquirrelRenderer.LAYER)) return SquirrelModel.createBodyLayer().bakeRoot();
        if (layer.equals(SeaOtterRenderer.LAYER)) return SeaOtterModel.createBodyLayer().bakeRoot();
        if (layer.equals(SeaOtterRenderer.PUP_LAYER)) return SeaOtterModel.createPupLayer().bakeRoot();
        if (layer.equals(new ModelLayerLocation(Identifier.parse("realistic_worldgen:capybara"), "main"))) {
            return CapybaraRenderer.Model.layer().bakeRoot();
        }
        throw new AssertionError(layer);
    }
}
