package org.realisticworldgen.client;

import java.util.ArrayList;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FaunaStampTests {
    private static final int INK = 0xff294f43;

    @Test void deferredIndexKeepsOneElementPerInkAndTheOriginalPose() {
        var gui = new GuiRenderState();
        var pose = new Matrix3x2f().translation(8, 12).scale(2);
        for (int i = 0; i < FaunaIndex.PAGE; i++) {
            int x = 19 + 25 * (i % 5), y = 56 + 25 * (i / 5);
            FaunaSilhouettes.submit(gui, pose, null, "moose", x, y+1, 1, 0xffd7ad6f);
            FaunaSilhouettes.submit(gui, pose, null, "moose", x, y, 1, INK);
        }
        pose.identity();
        var layers = new ArrayList<GuiElementRenderState>();
        gui.forEachElement(layers::add, GuiRenderState.TraverseRange.ALL);
        assertEquals(2 * FaunaIndex.PAGE, layers.size());
        var vertices = new FaunaStudyView.Bounds();
        for (var layer : layers) {
            assertEquals(GuiPipeline.DEFAULT, layer.pipeline());
            assertEquals(TextureSetup.noTexture(), layer.textureSetup());
            assertNull(layer.scissorArea());
            var bounds = layer.bounds();
            assertEquals(32, bounds.width());
            assertEquals(32, bounds.height());
            vertices.reset();
            layer.buildVertices(vertices);
            assertTrue(vertices.minX >= bounds.left() && vertices.maxX <= bounds.right());
            assertTrue(vertices.minY >= bounds.top() && vertices.maxY <= bounds.bottom());
            assertTrue(vertices.minX < vertices.maxX && vertices.minY < vertices.maxY);
        }
    }

    @Test void scaledSilhouetteHonoursScissorAndMissingSpeciesHasNoFallbackInk() {
        var gui = new GuiRenderState();
        var pose = new Matrix3x2f();
        var clip = new ScreenRectangle(30, 30, 30, 40);
        FaunaSilhouettes.submit(gui, pose, clip, "moose", 0, 0, 4, INK);
        FaunaSilhouettes.submit(gui, pose, clip, "moose", 80, 0, 4, INK);
        FaunaSilhouettes.submit(gui, pose, clip, "unlisted", 0, 0, 4, INK);
        var layers = new ArrayList<GuiElementRenderState>();
        gui.forEachElement(layers::add, GuiRenderState.TraverseRange.ALL);
        assertEquals(1, layers.size());
        assertEquals(clip, layers.getFirst().scissorArea());
        assertEquals(new ScreenRectangle(30, 30, 30, 34), layers.getFirst().bounds());
    }
}
