package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.SulfurCubeInnerLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.entity.animal.golem.CopperGolemOxidationLevels;
import net.minecraft.world.level.block.WeatheringCopper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs.Palette;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.instruction.InvokeInstruction;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MorphTextureTests {
    private static final Palette HONEY = new Palette(0x5a2c1e, 0xdc923d, 0xffebb3, 84);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    // Plain JVM tests don't run the Fabric state mixin.
    static final class Frame extends EntityRenderState implements FabricRenderState {
        private Object value;
        @SuppressWarnings("unchecked") @Override public <T> T getData(RenderStateDataKey<T> key) {
            assertSame(MorphTextures.PALETTE, key);
            return (T) value;
        }
        @Override public <T> void setData(RenderStateDataKey<T> key, T data) {
            assertSame(MorphTextures.PALETTE, key);
            value = data;
        }
    }

    @Test void noCoatLeaksAcrossFramesOrIntoNativePatterns() {
        var frame = new Frame();
        int blue = 0xff07338c;
        MorphTextures.capture(frame, HONEY);
        assertSame(HONEY, frame.getData(MorphTextures.PALETTE));
        int adapted = MorphTextures.fishTint(frame, blue);
        assertEquals(255, adapted >>> 24);
        assertTrue((adapted & 255) > (blue & 255));
        assertTrue((adapted & 255) > (adapted >> 8 & 255));
        MorphTextures.capture(frame, null);
        assertNull(frame.getData(MorphTextures.PALETTE));
        assertEquals(blue, MorphTextures.fishTint(frame, blue));
        var nativeSkin = Identifier.parse("minecraft:textures/entity/fish/tropical_b.png");
        assertSame(nativeSkin, MorphTextures.skin(frame, nativeSkin));
        assertEquals(blue, MorphTextures.pixel(blue, null));
    }

    @Test void alphaLineworkPaletteIdentityAndChannelOrder() {
        assertEquals(0x00eccb88, MorphTextures.pixel(0x00eccb88, HONEY));
        assertEquals(0xff181315, MorphTextures.pixel(0xff181315, HONEY));
        var id = Identifier.parse("minecraft:textures/entity/bat.png");
        var other = Identifier.parse("realistic_worldgen:textures/entity/bat.png");
        var full = new Palette(HONEY.shadow(), HONEY.mid(), HONEY.light(), 100);
        assertEquals(0x70dc923d, MorphTextures.pixel(0x70808080, full));
        assertEquals(0xffffebb3, MorphTextures.pixel(0xffffffff, full));
        assertNotEquals(MorphTextures.derivedId(id, HONEY), MorphTextures.derivedId(id, full));
        assertNotEquals(MorphTextures.derivedId(id, HONEY), MorphTextures.derivedId(other, HONEY));
    }

    @Test void packReloadUsesNewPixelsEvenForAnAlreadySelectedSkin() throws IOException {
        var skin = Identifier.parse("minecraft:textures/entity/cow/cow_cold.png");
        var provider = new MorphTextures.CoatProvider(skin, HONEY);
        var first = prepare(provider, skin, "/assets/minecraft/textures/entity/cow/cow_cold.png");
        var replacement = prepare(provider, skin, "/assets/minecraft/textures/entity/cow/cow_warm.png");
        assertNotEquals(first, replacement);
    }

    @Test void golemStagesAndBothSkeletonHorseAgesKeepTheirOwnTextures() throws IOException {
        var copper = new ArrayList<Identifier>();
        for (var stage : WeatheringCopper.WeatherState.values()) {
            var oxidation = CopperGolemOxidationLevels.getOxidationLevel(stage);
            copper.add(oxidation.texture());
            assertNotEquals(oxidation.texture(), oxidation.eyeTexture());
        }
        assertEquals(4, copper.size());
        var bodies = Map.of(
                "minecraft_copper_golem", copper,
                "minecraft_iron_golem", List.of(Identifier.parse("minecraft:textures/entity/iron_golem/iron_golem.png")),
                "minecraft_snow_golem", List.of(Identifier.parse("minecraft:textures/entity/snow_golem/snow_golem.png")),
                "minecraft_skeleton_horse", List.of(Identifier.parse("minecraft:textures/entity/horse/horse_skeleton.png"),
                        Identifier.parse("minecraft:textures/entity/horse/horse_skeleton_baby.png")));
        var outputs = new HashSet<IntBuffer>();
        for (var row : bodies.entrySet()) for (var id : row.getValue()) {
            var url = getClass().getResource("/assets/minecraft/" + id.getPath());
            assertNotNull(url, id.toString());
            var pack = ResourceProvider.fromMap(Map.of(id, new Resource(null, url::openStream)));
            try (var nativeSkin = net.minecraft.client.renderer.texture.TextureContents.load(pack, id)) {
                int[] original = nativeSkin.image().getPixels();
                assertTrue(outputs.add(IntBuffer.wrap(original)), id.toString());
                for (String form : List.of("warm", "pale", "shiny")) {
                    var palette = WildlifeMorphs.palette(row.getKey(), form);
                    assertNotNull(palette, row.getKey() + " " + form);
                    try (var coat = new MorphTextures.CoatProvider(id, palette).load(pack)) {
                        var image = coat.image();
                        assertEquals(nativeSkin.image().getWidth(), image.getWidth());
                        assertEquals(nativeSkin.image().getHeight(), image.getHeight());
                        int[] result = image.getPixels();
                        for (int i = 0; i < original.length; i++) assertEquals(original[i] >>> 24, result[i] >>> 24);
                        assertTrue(outputs.add(IntBuffer.wrap(result)), id + " " + form);
                    }
                }
            }
        }
        assertEquals(32, outputs.size());
    }

    @Test void selectedAgeSexSleepClimateAndTranslucentSourcesAreStillDistinct() throws IOException {
        var keys = new HashSet<Identifier>();
        var images = new HashSet<IntBuffer>();
        for (String name : List.of(
                "grey_seal/grey_seal", "grey_seal/grey_seal_cow", "grey_seal/grey_seal_pup",
                "reindeer", "reindeer_calf", "sugar_glider", "sugar_glider_sleep",
                "tiger_taiga", "tiger_taiga_asleep", "tiger_taiga_young_asleep", "tiger_young_asleep",
                "duck_hen", "duck_drake", "oilbird", "snail/garden_brown", "earthworm/earthworm_half",
                "comb_jelly/comb_jelly", "seahorse/orange_bright", "seahorse/orange",
                "minecraft:cow/cow_temperate_baby", "minecraft:cow/cow_cold_baby",
                "minecraft:ghast/happy_ghast", "minecraft:ghast/happy_ghast_baby",
                "minecraft:squid/glow_squid", "minecraft:sheep/sheep_wool", "minecraft:allay/allay",
                "minecraft:sulfur_cube/sulfur_cube_inner", "minecraft:sulfur_cube/sulfur_cube_outer_small")) {
            var id = Identifier.fromNamespaceAndPath(name.startsWith("minecraft:") ? "minecraft" : "realistic_worldgen",
                    "textures/entity/" + name.substring(name.indexOf(':') + 1) + ".png");
            assertTrue(keys.add(MorphTextures.derivedId(id, HONEY)), name);
            assertTrue(images.add(prepare(new MorphTextures.CoatProvider(id, HONEY), id,
                    "/assets/" + id.getNamespace() + "/" + id.getPath())), name);
        }
    }

    private static IntBuffer prepare(MorphTextures.CoatProvider provider, Identifier id, String path) throws IOException {
        var url = MorphTextureTests.class.getResource(path);
        assertNotNull(url, path);
        var original = ImageIO.read(url);
        var pack = ResourceProvider.fromMap(Map.of(id, new Resource(null, url::openStream)));
        try (var contents = provider.load(pack)) {
            var image = contents.image();
            assertEquals(original.getWidth(), image.getWidth());
            assertEquals(original.getHeight(), image.getHeight());
            int changed = 0;
            var pixels = IntBuffer.allocate(image.getWidth() * image.getHeight());
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int before = original.getRGB(x, y), after = image.getPixel(x, y);
                assertEquals(before >>> 24, after >>> 24, path);
                if (before >>> 24 != 0) {
                    assertEquals(MorphTextures.pixel(before, HONEY), after, path);
                    if (before != after) changed++;
                }
                pixels.put(after);
            }
            assertTrue(changed > 8, path);
            return pixels.flip();
        }
    }

    @Test void rendererHooksStillExistAndNonLivingSubmissionsUseTheCoat() throws IOException {
        assertCall(LivingEntityRenderer.class, "getRenderType", LivingEntityRenderer.class, "getTextureLocation");
        assertCall(LivingEntityRenderer.class, "submit", LivingEntityRenderer.class, "getModelTint");
        var types = net.minecraft.client.renderer.rendertype.RenderTypes.class;
        assertCall(RenderLayer.class, "renderColoredCutoutModel", types, "entityCutout");
        assertCall(SulfurCubeInnerLayer.class, "submit", types, "entityTranslucent");
        assertCall(net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer.class, "submitOnShoulder",
                net.minecraft.client.renderer.entity.ParrotRenderer.class, "getVariantTexture");
        assertCall(net.minecraft.client.renderer.entity.CopperGolemRenderer.class, "getTextureLocation",
                CopperGolemOxidationLevels.class, "getOxidationLevel");
        for (var renderer : List.of(CaveColonyRenderer.class, FlatSpriteRenderer.class, SnailRenderer.class,
                FreshwaterMusselRenderer.class, SeaSlugRenderer.class)) {
            assertCall(renderer, "submit", MorphTextures.class, "skin");
        }
    }

    private static void assertCall(Class<?> renderer, String method, Class<?> owner, String target) throws IOException {
        int calls = 0;
        try (var in = renderer.getResourceAsStream("/" + renderer.getName().replace('.', '/') + ".class")) {
            assertNotNull(in);
            for (var m : ClassFile.of().parse(in.readAllBytes()).methods()) {
                if (!m.methodName().equalsString(method)) continue;
                for (var op : m.code().orElseThrow()) {
                    if (op instanceof InvokeInstruction call && call.name().equalsString(target)
                            && call.owner().asInternalName().equals(owner.getName().replace('.', '/'))) calls++;
                }
            }
        }
        assertEquals(1, calls, renderer.getName() + "." + method + " -> " + target);
    }
}
