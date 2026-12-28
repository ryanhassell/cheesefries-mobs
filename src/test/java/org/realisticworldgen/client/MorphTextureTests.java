package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.SulfurCubeInnerLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.TropicalFishRenderState;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.CommonColors;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.item.DyeColor;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.entity.animal.golem.CopperGolemOxidationLevels;
import net.minecraft.world.level.block.WeatheringCopper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs.Palette;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.instruction.InvokeInstruction;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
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
        var cow = WildlifeMorphs.skinPalette("minecraft_cow", "real_a");
        assertNotNull(cow);
        MorphTextures.capture(frame, cow);
        assertSame(cow, frame.getData(MorphTextures.PALETTE));
        for (String form : List.of("temperate", "warm", "cold")) {
            var source = Identifier.parse("minecraft:textures/entity/cow/cow_" + form + ".png");
            MorphTextures.capture(frame, WildlifeMorphs.skinPalette("minecraft_cow", form));
            assertNull(frame.getData(MorphTextures.PALETTE));
            assertSame(source, MorphTextures.skin(frame, source));
        }
        assertEquals(0xff07338c, MorphTextures.pixel(0xff07338c, null));
    }

    @Test void tropicalFishKeepNativeBodyAndPatternDyes() {
        var preview = new VanillaFaunaPreview();
        var fish = new TropicalFishRenderState();
        for (var pattern : TropicalFish.Pattern.values()) {
            var choice = preview.select("minecraft_tropical_fish", pattern.name().toLowerCase(java.util.Locale.ROOT));
            assertNotNull(choice);
            assertNull(choice.palette());
            assertTrue(VanillaFaunaPreview.populate(fish, choice, null));
            assertEquals(pattern, fish.pattern);
            if (pattern == TropicalFish.Pattern.SUNSTREAK) {
                assertEquals(CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.BLUE), fish.baseColor);
                assertEquals(CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.GRAY), fish.patternColor);
            }
            if (pattern == TropicalFish.Pattern.STRIPEY) {
                assertEquals(CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.ORANGE), fish.baseColor);
                assertEquals(CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.GRAY), fish.patternColor);
            }
        }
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

    private static Resource resource(Identifier id) {
        var url = MorphTextureTests.class.getResource("/assets/" + id.getNamespace() + "/" + id.getPath());
        assertNotNull(url, id::toString);
        return new Resource(null, url::openStream);
    }

    @Test void onlyAnApprovedDesignCanResolveASeparateLayer() {
        var skin = Identifier.parse("minecraft:textures/entity/cow/cow_temperate.png");
        var selected = WildlifeMorphs.skinPalette("minecraft_cow", "real_a");
        assertNotNull(selected);
        assertEquals(Identifier.parse("realistic_worldgen:textures/coat/minecraft_cow.real_a/cow_temperate.png"),
                MorphTextures.paintedId(skin, selected));
        assertNull(MorphTextures.paintedId(skin, HONEY));
        assertNull(MorphTextures.paintedId(skin, new Palette(1, 2, 3, 100, selected.design())));
        assertNull(MorphTextures.paintedId(skin, new Palette(0, 0, 0, 0, "minecraft_cow.warm")));
        assertNull(MorphTextures.paintedId(Identifier.parse("other:" + skin.getPath()), selected));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/item/leather.png"), selected));
        assertNull(MorphTextures.paintedId(skin, WildlifeMorphs.skinPalette("beaver", "warm")));
        assertNotEquals(MorphTextures.derivedId(skin, selected),
                MorphTextures.derivedId(skin, WildlifeMorphs.skinPalette("minecraft_cow", "real_b")));
    }

    @Test void reloadRetriesMissingAndDirectSkinsWithoutReplacingLiveProviders() {
        var fox = WildlifeMorphs.skinPalette("minecraft_fox", "real_a");
        var awake = Identifier.parse("minecraft:textures/entity/fox/fox.png");
        var asleep = Identifier.parse("minecraft:textures/entity/fox/fox_sleep.png");
        var registered = MorphTextures.derivedId(awake, fox);
        var beaver = Identifier.parse("realistic_worldgen:textures/entity/beaver.png");
        var brown = MorphTextures.paintedId(beaver, WildlifeMorphs.skinPalette("beaver", "warm"));
        var choices = new HashMap<>(Map.of(awake, registered, asleep, asleep, beaver, brown));
        MorphTextures.discardPackChoices(choices);
        assertEquals(Map.of(awake, registered), choices);
    }

    @Test void packReloadUsesTheCurrentSourceAndOnlyTheSelectedMask() throws IOException {
        var skin = Identifier.parse("minecraft:textures/entity/cow/cow_temperate.png");
        var coat = WildlifeMorphs.skinPalette("minecraft_cow", "real_a");
        var layer = MorphTextures.paintedId(skin, coat);
        var other = MorphTextures.paintedId(skin, WildlifeMorphs.skinPalette("minecraft_cow", "real_b"));
        assertNotNull(layer);
        assertNotNull(other);
        var provider = new MorphTextures.CoatProvider(skin, coat);
        var pack = ResourceProvider.fromMap(Map.of(skin, resource(skin), layer, resource(layer), other, resource(other)));
        var first = overlay(provider, pack, skin, layer);
        var replacement = Identifier.parse("minecraft:textures/entity/cow/cow_warm.png");
        var swapped = ResourceProvider.fromMap(Map.of(skin, resource(replacement), layer, resource(layer)));
        assertNotEquals(first, overlay(provider, swapped, skin, layer));
        // Missing or incompatible drawings must fall back to the current pack, even after a good load.
        var missing = ResourceProvider.fromMap(Map.of(skin, resource(replacement), other, resource(other)));
        var original = unchanged(provider, missing, skin);
        // Same animal, different host ID. A temperate overlay must never paint the native warm cow.
        var nativeWarm = ResourceProvider.fromMap(Map.of(replacement, resource(replacement), layer, resource(layer)));
        assertEquals(original, unchanged(new MorphTextures.CoatProvider(replacement, coat), nativeWarm, replacement));
        assertEquals(original, unchanged(new MorphTextures.CoatProvider(skin, null), swapped, skin));
        var incompatible = Identifier.parse("minecraft:textures/entity/sheep/sheep_wool.png");
        var changedUv = ResourceProvider.fromMap(Map.of(skin, resource(replacement), layer, resource(incompatible)));
        assertEquals(original, unchanged(provider, changedUv, skin));
        assertEquals(original, unchanged(new MorphTextures.CoatProvider(skin, HONEY), swapped, skin));
        assertEquals(first, overlay(provider, pack, skin, layer));
    }

    private static IntBuffer overlay(MorphTextures.CoatProvider provider, ResourceProvider pack,
                                     Identifier skin, Identifier layer) throws IOException {
        try (var nativeSkin = TextureContents.load(pack, skin);
             var mask = TextureContents.load(pack, layer);
             var result = provider.load(pack)) {
            var src = nativeSkin.image();
            var art = mask.image();
            var image = result.image();
            assertEquals(src.getWidth(), image.getWidth());
            assertEquals(src.getHeight(), image.getHeight());
            int changed = 0, untouched = 0;
            for (int y = 0; y < src.getHeight(); ++y) for (int x = 0; x < src.getWidth(); ++x) {
                int before = src.getPixel(x, y), after = image.getPixel(x, y);
                int stroke = art.getPixel(x * art.getWidth() / src.getWidth(), y * art.getHeight() / src.getHeight());
                boolean protectedPixel = (before >>> 24) == 0 || ((before >> 16 & 255) <= 24
                        && (before >> 8 & 255) <= 24 && (before & 255) <= 24);
                if (protectedPixel || (stroke >>> 24) == 0) {
                    assertEquals(before, after);
                    if (!protectedPixel) untouched++;
                } else {
                    assertEquals((before & 0xff000000) | (stroke & 0xffffff), after);
                    if (after != before) changed++;
                }
            }
            assertTrue(changed > 8);
            assertTrue(untouched > 0);
            return IntBuffer.wrap(image.getPixels());
        }
    }

    @Test void traderSpotsStayOnMatchingBrownFleeceAndOffEquipment() throws IOException {
        String species = "minecraft_trader_llama";
        var spots = WildlifeMorphs.skinPalette(species, "real_b");
        var face = WildlifeMorphs.skinPalette(species, "real_a");
        var frame = new Frame();
        String prefix = "minecraft:textures/entity/llama/llama_";
        for (String age : List.of("", "_baby")) {
            var brown = Identifier.parse(prefix + "brown" + age + ".png");
            var white = Identifier.parse(prefix + "white" + age + ".png");
            var otherAge = Identifier.parse(prefix + "brown" + (age.isEmpty() ? "_baby" : "") + ".png");
            var layer = MorphTextures.paintedId(brown, spots);
            assertNotNull(layer);
            for (var color : List.of("white", "gray", "creamy"))
                assertNull(MorphTextures.paintedId(Identifier.parse(prefix + color + age + ".png"), spots));
            var blanket = Identifier.parse("minecraft:textures/entity/equipment/llama_body/trader_llama" + age + ".png");
            assertNull(MorphTextures.paintedId(blanket, spots));
            assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/equipment/llama_body/red.png"), spots));
            assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/other/llama_brown" + age + ".png"), spots));
            var provider = new MorphTextures.CoatProvider(brown, spots);
            var pack = ResourceProvider.fromMap(Map.of(brown, resource(brown), layer, resource(layer)));
            var marked = overlay(provider, pack, brown, layer);
            unchanged(provider, ResourceProvider.fromMap(Map.of(brown, resource(brown))), brown);
            for (var bad : List.of(otherAge, white))
                unchanged(provider, ResourceProvider.fromMap(Map.of(brown, resource(bad), layer, resource(layer))), brown);
            for (var bad : List.of(MorphTextures.paintedId(otherAge, spots), MorphTextures.paintedId(brown, face)))
                unchanged(provider, ResourceProvider.fromMap(Map.of(brown, resource(brown), layer, resource(bad))), brown);
            assertEquals(marked, overlay(provider, pack, brown, layer));
            MorphTextures.capture(frame, spots);
            assertSame(spots, frame.getData(MorphTextures.PALETTE));
            MorphTextures.capture(frame, WildlifeMorphs.skinPalette("minecraft_llama", "brown"));
            assertSame(brown, MorphTextures.skin(frame, brown));
        }
    }


    @Test void roanRequiresTheMatchingBrownBodyAndDrawingAtEachAge() throws IOException {
        var design = WildlifeMorphs.skinPalette("minecraft_horse", "real_b");
        var dun = WildlifeMorphs.skinPalette("minecraft_horse", "real_a");
        String prefix = "minecraft:textures/entity/horse/horse_";
        for (var age : List.of("", "_baby")) {
            var source = Identifier.parse(prefix + "brown" + age + ".png");
            var otherAge = Identifier.parse(prefix + "brown" + (age.isEmpty() ? "_baby" : "") + ".png");
            var ink = MorphTextures.paintedId(source, design);
            var otherInk = MorphTextures.paintedId(otherAge, design);
            assertNotNull(ink);
            assertNotNull(otherInk);
            assertNotEquals(ink, otherInk);
            assertNull(MorphTextures.paintedId(Identifier.parse(prefix + "black" + age + ".png"), design));
            assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/other/horse_brown" + age + ".png"), design));
            var provider = new MorphTextures.CoatProvider(source, design);
            var active = ResourceProvider.fromMap(Map.of(source, resource(source), ink, resource(ink)));
            var first = overlay(provider, active, source, ink);
            unchanged(provider, ResourceProvider.fromMap(Map.of(source, resource(source))), source);
            unchanged(provider, ResourceProvider.fromMap(Map.of(source, resource(otherAge), ink, resource(ink))), source);
            for (var wrong : List.of(otherInk, MorphTextures.paintedId(source, dun))) {
                unchanged(provider, ResourceProvider.fromMap(Map.of(source, resource(source), ink, resource(wrong))), source);
            }
            assertEquals(first, overlay(provider, active, source, ink));
        }
    }

    @Test void adultPointsAndBrowRejectCalfSheetsButRareCalvesStillRender() throws IOException {
        for (String name : List.of("camel", "dolphin")) {
            var design = WildlifeMorphs.skinPalette("minecraft_" + name, "real_a");
            var rare = WildlifeMorphs.skinPalette("minecraft_" + name, "shiny");
            var prefix = "minecraft:textures/entity/" + name + "/" + name;
            var adult = Identifier.parse(prefix + ".png");
            var calf = Identifier.parse(prefix + "_baby.png");
            var layer = MorphTextures.paintedId(adult, design);
            assertNull(MorphTextures.paintedId(calf, design));
            assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/other/" + name + ".png"), design));
            var provider = new MorphTextures.CoatProvider(adult, design);
            overlay(provider, ResourceProvider.fromMap(Map.of(adult, resource(adult), layer, resource(layer))), adult, layer);
            unchanged(provider, ResourceProvider.fromMap(Map.of(adult, resource(adult))), adult);
            unchanged(provider, ResourceProvider.fromMap(Map.of(adult, resource(calf), layer, resource(layer))), adult);
            var wrong = MorphTextures.paintedId(adult, rare);
            unchanged(provider, ResourceProvider.fromMap(Map.of(adult, resource(adult), layer, resource(wrong))), adult);
            for (var source : List.of(adult, calf)) {
                var original = MorphTextures.paintedId(source, rare);
                assertNotEquals(layer, original);
                overlay(new MorphTextures.CoatProvider(source, rare), ResourceProvider.fromMap(
                        Map.of(source, resource(source), original, resource(original))), source, original);
            }
        }
    }

    @Test void pandaCheeksRequireTheOriginalAdultFaceEvenAfterAPackSwap() throws IOException {
        var design = WildlifeMorphs.skinPalette("minecraft_panda", "real_a");
        var face = Identifier.parse("minecraft:textures/entity/panda/panda.png");
        var layer = MorphTextures.paintedId(face, design);
        var provider = new MorphTextures.CoatProvider(face, design);
        var stock = ResourceProvider.fromMap(Map.of(face, resource(face), layer, resource(layer)));
        var marked = overlay(provider, stock, face, layer);
        for (String file : List.of("panda_baby", "panda_brown", "panda_aggressive", "panda_worried",
                "panda_playful", "panda_weak", "panda_lazy", "aggressive_panda_baby", "brown_panda_baby",
                "lazy_panda_baby", "playful_panda_baby", "weak_panda_baby", "worried_panda_baby")) {
            var other = Identifier.parse("minecraft:textures/entity/panda/" + file + ".png");
            assertNull(MorphTextures.paintedId(other, design));
            unchanged(provider, ResourceProvider.fromMap(Map.of(face, resource(other), layer, resource(layer))), face);
            unchanged(provider, ResourceProvider.fromMap(Map.of(face, resource(face), layer, resource(other))), face);
        }
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/other/panda.png"), design));
        unchanged(provider, ResourceProvider.fromMap(Map.of(face, resource(face))), face);
        unchanged(provider, ResourceProvider.fromMap(Map.of(face, resource(face), layer, resource(face))), face);
        assertEquals(marked, overlay(provider, stock, face, layer));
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
            var pack = ResourceProvider.fromMap(Map.of(id, resource(id)));
            try (var nativeSkin = TextureContents.load(pack, id)) {
                int[] original = nativeSkin.image().getPixels();
                assertTrue(outputs.add(IntBuffer.wrap(original)), id.toString());
                assertEquals(List.of("base"), WildlifeMorphs.forms().get(row.getKey()));
                for (String form : List.of("base", "warm", "pale", "shiny")) {
                    var palette = WildlifeMorphs.palette(row.getKey(), form);
                    assertNull(palette, row.getKey() + " " + form);
                    assertSame(id, MorphTextures.apply(id, palette));
                    assertEquals(IntBuffer.wrap(original), unchanged(new MorphTextures.CoatProvider(id, palette), pack, id));
                }
            }
        }
        assertEquals(8, outputs.size());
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
            var pack = ResourceProvider.fromMap(Map.of(id, resource(id)));
            assertTrue(images.add(unchanged(new MorphTextures.CoatProvider(id, HONEY), pack, id)), name);
        }
    }

    private static IntBuffer unchanged(MorphTextures.CoatProvider provider, ResourceProvider pack,
                                       Identifier id) throws IOException {
        try (var src = TextureContents.load(pack, id); var result = provider.load(pack)) {
            assertEquals(src.image().getWidth(), result.image().getWidth(), id::toString);
            assertEquals(src.image().getHeight(), result.image().getHeight(), id::toString);
            int[] actual = result.image().getPixels();
            assertArrayEquals(src.image().getPixels(), actual, id::toString);
            return IntBuffer.wrap(actual);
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
