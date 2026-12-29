package org.realisticworldgen.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.ShoulderCoats;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs.Palette;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** An original skin for local animals, a private transparent marking layer for an extra
 * Minecraft appearance. Native and unrecognized skins never enter a coloring pass. */
public final class MorphTextures {
    public static final RenderStateDataKey<Palette> PALETTE =
            RenderStateDataKey.create(() -> "realistic_worldgen:wildlife_palette");
    private static final RenderStateDataKey<Byte> SHOULDERS =
            RenderStateDataKey.create(() -> "realistic_worldgen:shiny_parrots");

    // Client thread, one provider per source asset + palette, never per animal or frame.
    private static final Map<Palette, Map<Identifier, Identifier>> SKINS = new HashMap<>();

    private MorphTextures() {}

    static void install() {
        ClownfishLayer.install();
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "wildlife_skins"),
                (ResourceManagerReloadListener) MorphTextures::resourcesReloaded);
    }

    static void resourcesReloaded(ResourceManager resources) {
        FaunaPortraits.invalidate();
        ClownfishLayer.reload(resources);
        SKINS.values().forEach(MorphTextures::discardPackChoices);
    }

    static void discardPackChoices(Map<Identifier, Identifier> choices) {
        // TextureManager refreshes registered vanilla overlays. Fallbacks and direct
        // mod skins have no provider to notice that a drawing appeared or disappeared.
        choices.entrySet().removeIf(e -> e.getKey().equals(e.getValue())
                || e.getKey().getNamespace().equals(RealisticWorldgen.ID));
    }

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
        return mask == null ? source : apply(source, shoulderPalette(mask, left, source));
    }

    private static final Identifier RED_BLUE = Identifier.withDefaultNamespace("textures/entity/parrot/parrot_red_blue.png");

    static Palette shoulderPalette(byte mask, boolean left, Identifier source) {
        // The player's native shoulder data and attachment can arrive in different frames.
        if (ShoulderCoats.result(mask, left) != 1 || !RED_BLUE.equals(source)) return null;
        return WildlifeMorphs.skinPalette("minecraft_parrot", "real_a");
    }

    public static Identifier apply(Identifier source, Palette palette) {
        // The white bar uses the separately tinted pattern mesh. Never stamp the orange body.
        if (palette == null || source == null || ClownfishLayer.DESIGN.equals(palette.design())) return source;
        var textures = SKINS.computeIfAbsent(palette, ignored -> new HashMap<>());
        var result = textures.get(source);
        if (result != null) return result;
        var minecraft = Minecraft.getInstance();
        var drawing = paintedId(source, palette);
        var resources = minecraft.getResourceManager();
        if (drawing == null || resources.getResource(source).isEmpty() || resources.getResource(drawing).isEmpty()) {
            result = source;
        } else if (source.getNamespace().equals(RealisticWorldgen.ID)) {
            result = drawing;
        } else {
            result = derivedId(source, palette);
            minecraft.getTextureManager().registerProvider(result, new CoatProvider(source, palette));
        }
        textures.put(source, result);
        return result;
    }

    // These markings depend on the native body layout and colors at each age. Check decoded
    // ARGB on resource load only. A pack swap or a missing mask keeps the pack's body.
    private record BodySheet(int width, int height, int body, int mask) {
        BodySheet(int size, int body, int mask) {
            this(size, size, body, mask);
        }

        boolean matches(NativeImage image, NativeImage overlay) {
            return image.getWidth() == width && image.getHeight() == height
                    && overlay.getWidth() == width && overlay.getHeight() == height
                    && java.util.Arrays.hashCode(image.getPixels()) == body
                    && java.util.Arrays.hashCode(overlay.getPixels()) == mask;
        }
    }

    private static final Map<String, Map<String, BodySheet>> STRICT_SHEETS = Map.of(
            "minecraft_camel.real_a", Map.of(
                    "textures/entity/camel/camel.png", new BodySheet(128, 0xf734517d, 0x5fe1f7b9)),
            "minecraft_dolphin.real_a", Map.of(
                    "textures/entity/dolphin/dolphin.png", new BodySheet(64, 0x4ca2c86b, 0x52303d64)),
            "minecraft_panda.real_a", Map.of(
                    "textures/entity/panda/panda.png", new BodySheet(64, 0x31de0c31, 0x8b45ea3e)),
            "minecraft_trader_llama.real_b", Map.of(
                    "textures/entity/llama/llama_brown.png", new BodySheet(128, 64, 0xc57ae95d, 0x1d6063ca),
                    "textures/entity/llama/llama_brown_baby.png", new BodySheet(64, 0x326d0239, 0x0ab83390)),
            "minecraft_horse.real_b", Map.of(
                    "textures/entity/horse/horse_brown.png", new BodySheet(64, 0x93ec4953, 0xb5d030e0),
                    "textures/entity/horse/horse_brown_baby.png", new BodySheet(64, 0x2b817cdb, 0xb29b7d53)));

    /** The same design can have independent adult, baby, sleep, wet and other body sheets. */
    public static Identifier paintedId(Identifier source, Palette palette) {
        if (source == null || palette == null || palette.design().isEmpty()
                || !source.getPath().startsWith("textures/entity/")) return null;
        String key = palette.design();
        if (ClownfishLayer.DESIGN.equals(key) && !ClownfishLayer.PATTERN.equals(source)) return null;
        if (key.equals("hippo") && !HippoRenderer.ADULT.equals(source) && !HippoRenderer.CALF.equals(source)) return null;
        if (key.equals("walrus") && !WalrusRenderer.TEXTURE.equals(source) && !WalrusRenderer.BULL.equals(source))
            return null;
        if (key.equals("giraffe") && !GiraffeRenderer.COW.equals(source) && !GiraffeRenderer.BULL.equals(source)
                && !GiraffeRenderer.CALF.equals(source)) return null;
        if (key.equals("starfish") && !source.getPath().equals("textures/entity/starfish/starfish_ochre_purple.png"))
            return null;
        if (key.equals("platypus.field_a") && !source.getPath().equals("textures/entity/platypus.png")) return null;
        if (key.equals("catfish.field_a") && !CatfishRenderer.TEXTURE.equals(source)) return null;
        if (key.equals("reef_shark.field_a") && !ReefSharkRenderer.TEXTURE.equals(source)
                && !ReefSharkRenderer.STRIKE_TEXTURE.equals(source)) return null;
        if (key.equals("oilbird.field_a") && !OilbirdModel.SKIN.equals(source)) return null;
        if (key.equals("aardvark.field_a") && (!source.getNamespace().equals(RealisticWorldgen.ID)
                || !source.getPath().equals("textures/entity/aardvark.png"))) return null;
        if (key.equals("crested_porcupine.field_a") && (!source.getNamespace().equals("realistic_worldgen")
                || !source.getPath().equals("textures/entity/crested_porcupine.png"))) return null;
        if (key.equals("saiga.field_a") && !SaigaRenderer.SUMMER.equals(source)) return null;
        if (key.equals("secretarybird.field_a") && !source.getPath().equals("textures/entity/secretarybird.png")) return null;
        if (key.equals("peacock_mantis_shrimp.field_a")
                && !source.getPath().equals("textures/entity/peacock_mantis_shrimp.png")) return null;
        if (key.equals("shoebill.field_a") && !source.getPath().equals("textures/entity/shoebill.png")) return null;
        if (key.equals("ibex.field_a") && !IbexRenderer.MALE.equals(source) && !IbexRenderer.FEMALE.equals(source)) return null;
        if (key.equals("komodo_dragon.field_a") && !source.getPath().equals("textures/entity/komodo_dragon.png")) return null;
        if (key.equals("common_basilisk.field_a") && !source.getPath().equals("textures/entity/common_basilisk.png")) return null;
        if (key.equals("elephant.field_a") && !ElephantRenderer.ADULT.equals(source)) return null;
        if (key.equals("bison.field_a") && !BisonRenderer.TEXTURE.equals(source)) return null;
        if (key.equals("white_rhinoceros.field_a") && !RhinocerosRenderer.TEXTURE.equals(source)) return null;
        if (key.equals("mole.field_a") && !MoleRenderer.TEXTURE.equals(source)) return null;
        if (key.equals("mudskipper.field_a") && !MudskipperRenderer.TEXTURE.equals(source)) return null;
        if (key.equals("oarfish.field_a") && !source.getPath().equals("textures/entity/oarfish.png")) return null;
        if (key.equals("sugar_glider.field_a") && !source.equals(SugarGliderRenderer.TEXTURE)
                && !source.equals(SugarGliderRenderer.SHUT)) return null;
        if (key.equals("canary.field_a") && !CanaryRenderer.TEXTURE.equals(source)) return null;
        if (key.equals("snow_monkey.field_a") && !SnowMonkeyRenderer.TEXTURE.equals(source)) return null;
        if (key.equals("snowshoe_hare.field_a") && !switch (source.getPath()) {
            case "textures/entity/snowshoe_hare/snowshoe_hare.png", "textures/entity/snowshoe_hare/snowshoe_hare_sleep.png",
                 "textures/entity/snowshoe_hare/snowshoe_hare_moult.png", "textures/entity/snowshoe_hare/snowshoe_hare_moult_sleep.png" -> true;
            default -> false;
        }) return null;
        if (key.equals("glass_frog.field_a") && (!source.getNamespace().equals(RealisticWorldgen.ID)
                || !source.getPath().equals("textures/entity/glass_frog.png"))) return null;
        if (key.equals("gorilla.field_a") && !source.getPath().equals("textures/entity/gorilla.png")
                && !source.getPath().equals("textures/entity/gorilla_silverback.png")) return null;
        if (key.equals("red_kangaroo.field_a") && !source.getPath().equals("textures/entity/red_kangaroo.png")
                && !source.getPath().equals("textures/entity/red_kangaroo_blue.png")) return null;
        if (key.equals("wandering_albatross.field_a") && !source.getPath().equals("textures/entity/wandering_albatross.png")) return null;
        if ((key.equals("narwhal.field_a") || key.equals("narwhal"))
                && !NarwhalRenderer.TEXTURE.equals(source)) return null;
        if (key.equals("alligator_snapping_turtle.field_a")
                && !source.getPath().equals("textures/entity/alligator_snapping_turtle.png")) return null;
        if (key.equals("marmot.field_a") && !MarmotRenderer.skin(false).equals(source)) return null;
        if (key.equals("lion.field_a") && !LionRenderer.skin(false, false).equals(source)
                && !LionRenderer.skin(false, true).equals(source)) return null;
        if (key.equals("maned_wolf.field_a") && !ManedWolfRenderer.STANDARD.equals(source)) return null;
        if (key.equals("mountain_goat.field_a") && !MountainGoatRenderer.STANDARD.equals(source)) return null;
        if (key.equals("thorny_devil.field_a") && !ThornyDevilRenderer.STANDARD.equals(source)) return null;
        int split = key.indexOf('.');
        String species = split < 0 ? key : key.substring(0, split);
        String form = split < 0 ? "shiny" : key.substring(split + 1);
        boolean vanilla = species.startsWith("minecraft_");
        if (!source.getNamespace().equals(vanilla ? "minecraft" : RealisticWorldgen.ID)
                || !palette.equals(WildlifeMorphs.skinPalette(species, form))) return null;
        String path = source.getPath();
        if (key.equals("crab.field_a") && !CrabRenderer.TEXTURE.equals(source)) return null;
        if (key.equals("duck.field_a") && !DuckRenderer.HEN.equals(source)) return null;
        if (key.equals("pupfish.field_a") && !PupfishModel.TEXTURE_DULL.equals(source)) return null;
        var allowed = STRICT_SHEETS.get(key);
        if (allowed != null && !allowed.containsKey(path)) return null;
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "textures/coat/" + palette.design()
                + "/" + path.substring(path.lastIndexOf('/') + 1));
    }

    static Identifier derivedId(Identifier source, Palette palette) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "wildlife_skin/"
                + (palette.design().isEmpty() ? "" : palette.design() + "/")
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
            this.palette = palette;
        }

        @Override public TextureContents prepareState(ResourceManager resources, Identifier id) throws IOException {
            return load(resources);
        }

        TextureContents load(ResourceProvider resources) throws IOException {
            var contents = TextureContents.load(resources, source);
            var draw = source.getNamespace().equals("minecraft") ? paintedId(source, palette) : null;
            try (var layer = draw != null && resources.getResource(draw).isPresent()
                    ? TextureContents.load(resources, draw) : null) {
                if (layer == null) return contents;
                var image = contents.image();
                var overlay = layer.image();
                var allowed = STRICT_SHEETS.get(palette.design());
                if (allowed != null) {
                    var expected = allowed.get(source.getPath());
                    if (expected == null || !expected.matches(image, overlay)) return contents;
                }
                // A replacement with different UV proportions cannot safely wear this drawing.
                if ((long) image.getWidth() * overlay.getHeight() !=
                        (long) image.getHeight() * overlay.getWidth()) return contents;
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int stroke = overlay.getPixel(x * overlay.getWidth() / image.getWidth(),
                                y * overlay.getHeight() / image.getHeight());
                        if ((stroke >>> 24) == 0) continue;
                        int original = image.getPixel(x, y);
                        int mapped = CoatPaint.stamp(original, original, stroke);
                        if (mapped != original) image.setPixel(x, y, mapped);
                    }
                }
                return contents;
            } catch (IOException | RuntimeException | Error failure) {
                contents.close();
                throw failure;
            }
        }
    }

    /** Offline paint tool only. Piecewise shadow / midtone / highlight ramp. Keep the alpha channel bit-for-bit
     * (including translucent fins), very dark eyes and linework, and some of the original
     * chroma in saturated beaks, crests and markings even on a very pale coat. */
    public static int pixel(int argb, Palette palette) {
        if (palette == null || palette.strength() == 0 || (argb >>> 24) == 0) return argb;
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

    private static int blend(int from, int to, int amount, int total) {
        int original = total - amount, half = total / 2;
        int r = ((from >> 16 & 255) * original + (to >> 16 & 255) * amount + half) / total;
        int g = ((from >> 8 & 255) * original + (to >> 8 & 255) * amount + half) / total;
        int b = ((from & 255) * original + (to & 255) * amount + half) / total;
        return r << 16 | g << 8 | b;
    }
}
