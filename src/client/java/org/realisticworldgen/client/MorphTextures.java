package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.ShoulderCoats;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs.Palette;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Color the actual skin chosen for this pose. The original model, UVs, cutout, lighting,
 * native pattern and any separate equipment or held-item layers remain in charge. */
public final class MorphTextures {
    public static final RenderStateDataKey<Palette> PALETTE =
            RenderStateDataKey.create(() -> "realistic_worldgen:wildlife_palette");
    private static final RenderStateDataKey<Byte> SHOULDERS =
            RenderStateDataKey.create(() -> "realistic_worldgen:shiny_parrots");

    // Client thread, one provider per source asset + palette, never per animal or frame.
    private static final Map<Palette, Map<Identifier, Identifier>> SKINS = new HashMap<>();

    private MorphTextures() {}

    public static void capture(EntityRenderState state, Palette palette) {
        var frame = (FabricRenderState) state;
        // Also clear reused states, without allocating a data map for unrelated entities.
        if (palette != null || frame.getData(PALETTE) != null) frame.setData(PALETTE, palette);
    }

    public static Identifier skin(EntityRenderState state, Identifier source) {
        return apply(source, ((FabricRenderState) state).getData(PALETTE));
    }

    public static void captureShoulders(EntityRenderState state, byte mask) {
        var frame = (FabricRenderState) state;
        if (mask != 0 || frame.getData(SHOULDERS) != null) frame.setData(SHOULDERS, mask);
    }

    public static Identifier shoulder(EntityRenderState state, boolean left, Identifier source) {
        Byte mask = ((FabricRenderState) state).getData(SHOULDERS);
        if (mask == null || !ShoulderCoats.shiny(mask, left)) return source;
        return apply(source, WildlifeMorphs.palette("minecraft_parrot", "shiny"));
    }

    public static Identifier apply(Identifier source, Palette palette) {
        if (palette == null || source == null) return source;
        var textures = SKINS.computeIfAbsent(palette, ignored -> new HashMap<>());
        var result = textures.get(source);
        if (result != null) return result;
        var minecraft = Minecraft.getInstance();
        // A third-party renderer can supply a runtime texture with no underlying resource.
        if (minecraft.getResourceManager().getResource(source).isEmpty()) {
            textures.put(source, source);
            return source;
        }
        result = derivedId(source, palette);
        minecraft.getTextureManager().registerProvider(result, new CoatProvider(source, palette));
        textures.put(source, result);
        return result;
    }

    static Identifier derivedId(Identifier source, Palette palette) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "wildlife_skin/"
                + Integer.toHexString(palette.shadow()) + "_" + Integer.toHexString(palette.mid()) + "_"
                + Integer.toHexString(palette.light()) + "_" + palette.strength()
                + "/" + source.getNamespace() + "/" + source.getPath());
    }

    /** Minecraft owns the image and schedules a fresh prepareState on every resource pack reload.
     * Loading a private copy of the *source* preserves pack metadata and leaves the original alone. */
    static final class CoatProvider extends TextureProvider2d {
        private final Identifier source;
        private final Palette palette;

        CoatProvider(Identifier source, Palette palette) {
            this.source = source;
            // The patina changes while the same copper golem ages. Preserve at least
            // a third of each stage's copper/verdigris color, even on a rare coat.
            this.palette = source.getNamespace().equals("minecraft")
                    && source.getPath().startsWith("textures/entity/copper_golem/") && palette.strength() > 66
                    ? new Palette(palette.shadow(), palette.mid(), palette.light(), 66) : palette;
        }

        @Override public TextureContents prepareState(ResourceManager resources, Identifier id) throws IOException {
            return load(resources);
        }

        TextureContents load(ResourceProvider resources) throws IOException {
            var contents = TextureContents.load(resources, source);
            try {
                var image = contents.image();
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int argb = image.getPixel(x, y);
                        int mapped = pixel(argb, palette);
                        if (mapped != argb) image.setPixel(x, y, mapped);
                    }
                }
                return contents;
            } catch (RuntimeException | Error failure) {
                contents.close();
                throw failure;
            }
        }
    }

    /** Piecewise shadow / midtone / highlight ramp. Keep the alpha channel bit-for-bit
     * (including translucent fins), very dark eyes and linework, and some of the original
     * chroma in saturated beaks, crests and markings even on a very pale coat. */
    public static int pixel(int argb, Palette palette) {
        if (palette == null || (argb >>> 24) == 0) return argb;
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        int brightest = Math.max(r, Math.max(g, b));
        if (brightest <= 24) return argb;
        int chroma = brightest - Math.min(r, Math.min(g, b));
        int strength = palette.strength() * (256 - Math.max(0, chroma - 96) / 2) / 256;
        int value = (54 * r + 183 * g + 19 * b + 128) >> 8;
        int color = value < 128 ? blend(palette.shadow(), palette.mid(), value, 128)
                : blend(palette.mid(), palette.light(), value - 128, 127);
        return argb & 0xff000000 | blend(argb, color, strength, 100);
    }

    /** A tropical fish's base dye multiplies the grayscale body AFTER texturing. Give dark
     * dyes enough light to show the coat, keeping the separate native pattern and its dye. */
    public static int fishTint(EntityRenderState state, int dye) {
        var palette = ((FabricRenderState) state).getData(PALETTE);
        if (palette == null) return dye;
        return dye & 0xff000000 | blend(dye, 0xffffff, palette.strength(), 200);
    }

    private static int blend(int from, int to, int amount, int total) {
        int original = total - amount, half = total / 2;
        int r = ((from >> 16 & 255) * original + (to >> 16 & 255) * amount + half) / total;
        int g = ((from >> 8 & 255) * original + (to >> 8 & 255) * amount + half) / total;
        int b = ((from & 255) * original + (to & 255) * amount + half) / total;
        return r << 16 | g << 8 | b;
    }
}
