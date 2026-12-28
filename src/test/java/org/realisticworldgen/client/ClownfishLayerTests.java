package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.animal.fish.TropicalFishSmallModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.TropicalFishRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.CommonColors;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.item.DyeColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.ClownfishLayer.*;

class ClownfishLayerTests {
    private static final String SPECIES = "minecraft_tropical_fish";
    private static final Identifier MASK = Identifier.parse(
            "realistic_worldgen:textures/coat/minecraft_tropical_fish.real_a/tropical_a_pattern_1.png");

    // In plain JUnit the vanilla state has no Fabric mixin.
    static final class Frame extends TropicalFishRenderState implements FabricRenderState {
        private Object data;
        @Override @SuppressWarnings("unchecked") public <T> T getData(RenderStateDataKey<T> key) {
            assertSame(MorphTextures.PALETTE, key);
            return (T) data;
        }
        @Override public <T> void setData(RenderStateDataKey<T> key, T value) {
            assertSame(MorphTextures.PALETTE, key);
            data = value;
        }
    }

    private final Frame fish = new Frame();
    private final VanillaFaunaPreview preview = new VanillaFaunaPreview();
    private final Map<Identifier, Resource> pack = new HashMap<>();

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private void show(String form) {
        var choice = preview.select(SPECIES, form);
        assertNotNull(choice);
        assertTrue(VanillaFaunaPreview.populate(fish, choice, null));
        MorphTextures.capture(fish, choice.palette());
    }

    @BeforeEach void marked() {
        for (var id : List.of(BODY, PATTERN, MASK)) {
            var url = getClass().getResource("/assets/" + id.getNamespace() + "/" + id.getPath());
            assertNotNull(url, id::toString);
            pack.put(id, new Resource(null, url::openStream));
        }
        reload(ResourceProvider.fromMap(pack));
        show("real_a");
        assertEquals(MASK, selection(fish));
    }

    @Test void allDyesAndPatternsRecheckedEvenWithAStaleSelection() {
        int hits = 0;
        for (var p : TropicalFish.Pattern.values()) for (var base : DyeColor.values()) for (var bar : DyeColor.values()) {
            fish.pattern = p;
            fish.baseColor = CommonColors.TEXTURE_TINT_COLORS.pick(base);
            fish.patternColor = CommonColors.TEXTURE_TINT_COLORS.pick(bar);
            boolean eligible = new TropicalFish.Variant(p, base, bar).equals(TropicalFish.COMMON_VARIANTS.get(5));
            assertEquals(eligible ? MASK : null, selection(fish));
            if (eligible) hits++;
        }
        assertEquals(1, hits);
        show("real_a");
        fish.entityType = EntityTypes.COD;
        assertNull(selection(fish));
        show("real_a");
        MorphTextures.capture(fish, WildlifeMorphs.skinPalette("minecraft_cow", "real_a"));
        assertNull(selection(fish));
    }

    @Test void guideAndReusedFramesKeepBodyAndBothNativeDyes() {
        var ink = WildlifeMorphs.skinPalette(SPECIES, "real_a");
        assertEquals(MASK, MorphTextures.paintedId(PATTERN, ink));
        assertNull(MorphTextures.paintedId(BODY, ink));
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace("textures/entity/fish/tropical_a_pattern_2.png"), ink));
        assertEquals(BODY, MorphTextures.skin(fish, BODY));
        assertEquals(PATTERN, MorphTextures.skin(fish, PATTERN));
        int body = fish.baseColor, bar = fish.patternColor;
        show("kob");
        assertEquals(body, fish.baseColor);
        assertEquals(bar, fish.patternColor);
        assertNull(selection(fish));
        show("real_a");
        assertEquals(MASK, selection(fish));
        MorphTextures.capture(fish, null);
        assertNull(selection(fish));

        var index = new FaunaIndex();
        var forms = WildlifeMorphs.forms().get(SPECIES);
        assertEquals(13, forms.size());
        assertEquals("real_a", forms.get(12));
        for (boolean seen : new boolean[]{false, true, false}) {
            index.refresh(forms.stream().map(k -> new WildlifeDiscoveries.Entry(SPECIES, k,
                    k.equals("kob") || (seen && k.equals("real_a")), "", 0, 0)).toList(), "minecraft:overworld");
            index.cycleKnown(-1);
            assertEquals(seen ? "real_a" : "kob", index.entry().form());
            index.cycleKnown(1);
            assertEquals("kob", index.entry().form());
        }
    }

    @Test void submitUsesNativeCutoutOrderLightTintAndInvisibility() {
        var models = EntityModelSet.vanilla();
        var layer = new ClownfishLayer(() -> null, models);
        var poses = new PoseStack();
        var calls = new java.util.ArrayList<String>();
        var collector = (SubmitNodeCollector) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SubmitNodeCollector.class}, (proxy, method, args) -> {
                    calls.add(method.getName());
                    if (method.getName().equals("order")) {
                        assertEquals(1, args[0]);
                        return proxy;
                    }
                    assertEquals("submitModel", method.getName());
                    assertInstanceOf(TropicalFishSmallModel.class, args[0]);
                    assertSame(fish, args[1]);
                    assertSame(poses, args[2]);
                    assertSame(RenderTypes.entityCutout(MASK), args[3]);
                    assertEquals(0xb000d0, args[4]);
                    assertEquals(fish.patternColor, args[6]);
                    assertEquals(fish.outlineColor, args[8]);
                    return null;
                });
        fish.outlineColor = 0xff123456;
        fish.isInvisible = true;
        layer.submit(poses, collector, 0xb000d0, fish, 0, 0);
        fish.isInvisible = false;
        show("kob");
        layer.submit(poses, collector, 0xb000d0, fish, 0, 0);
        assertTrue(calls.isEmpty());
        show("real_a");
        layer.submit(poses, collector, 0xb000d0, fish, 0, 0);
        assertEquals(List.of("order", "submitModel"), calls);
    }

    @Test void reloadRefusesEachMissingCorruptOrSubstitutedSheetAndRecovers() {
        for (var id : List.of(BODY, PATTERN, MASK)) {
            var clean = pack.remove(id);
            reload(ResourceProvider.fromMap(pack));
            assertNull(selection(fish));
            for (var bad : List.of(pack.values().iterator().next(),
                    new Resource(null, () -> new ByteArrayInputStream(new byte[16])),
                    new Resource(null, () -> { throw new IOException("unreadable"); }))) {
                pack.put(id, clean);
                reload(ResourceProvider.fromMap(pack));
                assertEquals(MASK, selection(fish));
                pack.put(id, bad);
                reload(ResourceProvider.fromMap(pack));
                assertNull(selection(fish));
            }
            pack.put(id, clean);
            reload(ResourceProvider.fromMap(pack));
            assertEquals(MASK, selection(fish));
        }
    }
}
