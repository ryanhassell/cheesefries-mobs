package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

import java.util.List;
import java.util.Map;

/** A single inspection model per open journal. No world entity or per-frame texture creation. */
final class FaunaStudyView {
    // The 26.4.1 skin viewport has its origin at bottom centre and offsets each root by -1.601.
    private static final float VIEW_OFFSET = 1.6010001f;
    private final VanillaFaunaPreview vanilla = new VanillaFaunaPreview();
    private Frame frame;
    private String species, form;
    private Identifier source;
    private WildlifeMorphs.Palette palette;

    void clear() {
        vanilla.clear();
        frame = null;
        source = null;
        palette = null;
        species = form = null;
    }

    boolean draw(GuiGraphicsExtractor g, String animal, String variant, int x, int y, int w, int h, float yaw) {
        if (VanillaFaunaPreview.usesRenderer(animal)) return vanilla.draw(g,animal,variant,x,y,w,h,yaw);
        if (!animal.equals(species) || !variant.equals(form)) {
            var body = FaunaStudies.body(animal,variant);
            if (body == null) return false;
            frame = new Frame(animal,variant);
            source = body.texture();
            palette = WildlifeMorphs.skinPalette(animal,variant);
            species = animal;
            form = variant;
        }
        frame.fit(yaw,w,h);
        // Keep the pose, but follow pack changes while this page stays open.
        g.skin(frame.model,MorphTextures.apply(source,palette),frame.zoom,0,0,0,x,y,x+w,y+h);
        return true;
    }

    /** Fit the *visible* geometry, not the hitbox. This accounts for antlers, wings and fins,
     * and ignores hidden young/alternate parts or the unused members of a flock. */
    static final class Frame {
        final ModelPart turn, incline, origin;
        final Model.Simple model;
        final boolean flat;
        final Bounds bounds = new Bounds();
        private float lastYaw = Float.NaN;
        private int width, height;
        private float spanX, spanY;
        float zoom;

        Frame(String animal, String variant) {
            var root = FaunaStudies.build(animal,variant);
            flat = FaunaStudies.flat(animal);
            turn = wrap(root);
            incline = wrap(turn);
            origin = wrap(incline);
            model = new Model.Simple(origin,RenderTypes::entityTranslucent);
            incline.xRot = (float)Math.toRadians(switch (animal) {
                // Lead with the field marks the reader came to inspect. These three
                // variants are most easily identified by markings on the underside.
                case "manta_ray" -> "shiny".equals(variant) ? -50 : 45;
                case "whale" -> "warm".equals(variant) ? -42 : 14;
                case "painted_turtle" -> "pale".equals(variant) ? -42 : 14;
                case "puddling_butterflies", "pocket_gopher" -> 45;
                case "anaconda", "oarfish", "garter_snake", "dragonfly", "kingfisher" -> 26;
                default -> flat ? 0 : 14;
            });
        }

        private static ModelPart wrap(ModelPart child) {
            return new ModelPart(List.of(),Map.of("body",child));
        }

        // Sample projected spans once per selection. The margin covers the gaps between angles.
        // Each drag then changes the centre, with fixed magnification for the whole turn.
        private void measure() {
            var pose = new PoseStack();
            for (int i = 0; i < (flat ? 1 : 24); i++) {
                turn.yRot = (float)Math.toRadians(15*i);
                bounds.reset();
                incline.render(pose,bounds,0,0);
                spanX = Math.max(spanX, bounds.maxX-bounds.minX);
                spanY = Math.max(spanY, bounds.maxY-bounds.minY);
            }
        }

        void fit(float yaw, int w, int h) {
            if (lastYaw == yaw && w == width && h == height) return;
            if (spanX == 0) measure();
            turn.yRot = flat ? 0f : (float)Math.toRadians(-yaw);
            bounds.reset();
            incline.render(new PoseStack(),bounds,0,0);
            if (!(spanX>0 && spanY>0 && Float.isFinite(spanX) && Float.isFinite(spanY))) {
                throw new IllegalStateException("Empty field guide model");
            }
            zoom = .94f * Math.min(w/spanX, h/spanY);
            float centerX = (bounds.maxX+bounds.minX)*.5f, centerY = (bounds.maxY+bounds.minY)*.5f;
            origin.setPos(-16*centerX,16*(VIEW_OFFSET-h/(2*zoom)-centerY),0);
            width = w;
            height = h;
            lastYaw = yaw;
        }
    }

    static final class Bounds implements VertexConsumer {
        float minX, minY, maxX, maxY;
        void reset() {
            minX = minY = Float.POSITIVE_INFINITY;
            maxX = maxY = Float.NEGATIVE_INFINITY;
        }
        @Override public void addVertex(float x, float y, float z, int color, float u, float v, int overlay,
                                         int light, float nx, float ny, float nz) {
            addVertex(x,y,z);
        }
        @Override public VertexConsumer addVertex(float x,float y,float z) {
            minX = Math.min(minX,x);
            minY = Math.min(minY,y);
            maxX = Math.max(maxX,x);
            maxY = Math.max(maxY,y);
            return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) { return this; }
        @Override public VertexConsumer setColor(int color) { return this; }
        @Override public VertexConsumer setUv(float u,float v) { return this; }
        @Override public VertexConsumer setUv1(int u,int v) { return this; }
        @Override public VertexConsumer setUv2(int u,int v) { return this; }
        @Override public VertexConsumer setUv3(float u,float v) { return this; }
        @Override public VertexConsumer setNormal(float x,float y,float z) { return this; }
        @Override public VertexConsumer setLineWidth(float width) { return this; }
    }
}
