package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.animal.fish.TropicalFishSmallModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.TropicalFishRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.TropicalFishRenderState;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.CommonColors;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.item.DyeColor;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

/** A continuation in the transparent gaps of the small pattern, with its own native dye. */
final class ClownfishLayer extends RenderLayer<TropicalFishRenderState, EntityModel<TropicalFishRenderState>> {
    static final String DESIGN = "minecraft_tropical_fish.real_a";
    static final Identifier BODY = Identifier.withDefaultNamespace("textures/entity/fish/tropical_a.png");
    static final Identifier PATTERN = Identifier.withDefaultNamespace("textures/entity/fish/tropical_a_pattern_1.png");
    private static volatile Identifier drawing;
    private final TropicalFishSmallModel model;

    static void install() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (type == EntityTypes.TROPICAL_FISH && renderer.getClass() == TropicalFishRenderer.class) {
                helper.register(new ClownfishLayer((TropicalFishRenderer) renderer, context.getModelSet()));
            }
        });
    }

    ClownfishLayer(RenderLayerParent<TropicalFishRenderState, EntityModel<TropicalFishRenderState>> parent,
                   EntityModelSet models) {
        super(parent);
        model = new TropicalFishSmallModel(models.bakeLayer(ModelLayers.TROPICAL_FISH_SMALL_PATTERN));
    }

    // Check the decoded sheets once per reload. Even a same-size pack can move the band.
    static void reload(ResourceProvider pack) {
        drawing = null;
        var ink = WildlifeMorphs.skinPalette("minecraft_tropical_fish", "real_a");
        var mask = MorphTextures.paintedId(PATTERN, ink);
        try {
            if (mask != null && matches(pack, BODY, 0x91493515) && matches(pack, PATTERN, 0x8b8f9741)
                    && matches(pack, mask, 0x354e91e2)) drawing = mask;
        } catch (IOException | RuntimeException ignored) {
            // Keep both vanilla passes on a missing or unreadable sheet.
        }
    }

    private static boolean matches(ResourceProvider pack, Identifier id, int hash) throws IOException {
        try (var contents = TextureContents.load(pack, id)) {
            var image = contents.image();
            return image.getWidth() == 32 && image.getHeight() == 32 && Arrays.hashCode(image.getPixels()) == hash;
        }
    }

    static Identifier selection(TropicalFishRenderState state) {
        var mask = drawing;
        if (mask == null || state.entityType != EntityTypes.TROPICAL_FISH || state.pattern != TropicalFish.Pattern.KOB
                || state.baseColor != CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.ORANGE)
                || state.patternColor != CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.WHITE)) return null;
        var ink = ((FabricRenderState) state).getData(MorphTextures.PALETTE);
        return ink != null && ink.equals(WildlifeMorphs.skinPalette("minecraft_tropical_fish", "real_a")) ? mask : null;
    }

    @Override public void submit(PoseStack poses, SubmitNodeCollector collector, int light,
                                 TropicalFishRenderState state, float yaw, float pitch) {
        var mask = selection(state);
        if (mask != null) coloredCutoutModelCopyLayerRender(model, mask, poses, collector, light, state, state.patternColor, 1);
    }
}
