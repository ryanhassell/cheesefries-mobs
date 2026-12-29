package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.state.gui.pip.GuiSkinRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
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

    static float openingPitch(String animal, String variant) {
        // The translucent adult uses the living renderer. Show the eyespots from above.
        if ("glass_frog".equals(animal) && "field_a".equals(variant)) return 35;
        return VanillaFaunaPreview.usesRenderer(animal) ? VanillaFaunaPreview.OPENING_PITCH : bodyPitch(animal,variant);
    }

    private static float bodyPitch(String animal, String variant) {
        return switch (animal) {
            case "duck", "gorilla" -> "field_a".equals(variant) ? 35 : 14;
            case "komodo_dragon" -> "field_a".equals(variant) ? -50 : 14;
            case "manta_ray" -> "shiny".equals(variant) ? -50 : 45;
            case "narwhal" -> "shiny".equals(variant) ? 42 : 14;
            case "walrus" -> "shiny".equals(variant) ? -68 : 14;
            case "whale" -> "warm".equals(variant) ? -42 : 14;
            case "painted_turtle" -> "pale".equals(variant) ? -42 : 14;
            case "mole" -> "field_a".equals(variant) ? -52 : 14;
            case "crested_porcupine" -> "field_a".equals(variant) ? 45 : 14;
            case "crab" -> "field_a".equals(variant) ? 55 : 14;
            case "platypus" -> "field_a".equals(variant) ? -42 : 14;
            case "puddling_butterflies", "pocket_gopher" -> 45;
            case "anaconda", "oarfish", "garter_snake", "dragonfly", "kingfisher" -> 26;
            default -> FaunaStudies.flat(animal) ? 0 : 14;
        };
    }

    static float limitPitch(float degrees) {
        // Reversed gestures should return to the same projection, even after a fractional drag.
        return (float)(Math.rint(Math.clamp(degrees,-80f,80f)*10_000d)/10_000d);
    }

    static float dragPitch(float initial, float opening, double dy) {
        // Keep the automatic view on horizontal drags, including slight vertical hand movement.
        if (Math.abs(dy) <= 3) return initial;
        float start = Float.isNaN(initial) ? opening : initial;
        return limitPitch((float)(start + (dy - Math.copySign(3,dy))*2.6));
    }

    boolean draw(GuiGraphicsExtractor g, String animal, String variant, int x, int y, int w, int h, float yaw, float pitch) {
        var picture = picture(g,animal,variant,x,y,w,h,yaw,pitch,false);
        if (picture == null) return false;
        g.guiRenderState.addPicturesInPictureState(picture);
        return true;
    }

    PictureInPictureRenderState picture(GuiGraphicsExtractor g, String animal, String variant,
                                         int x, int y, int w, int h, float yaw, float pitch, boolean still) {
        if (VanillaFaunaPreview.usesRenderer(animal)) {
            float elevation = Float.isNaN(pitch) ? openingPitch(animal,variant) : pitch;
            return vanilla.picture(g,animal,variant,x,y,w,h,yaw,elevation);
        }
        if (!animal.equals(species) || !variant.equals(form)) {
            var body = FaunaStudies.body(animal,variant);
            if (body == null) return null;
            frame = new Frame(animal,variant);
            source = body.texture();
            palette = WildlifeMorphs.skinPalette(animal,variant);
            species = animal;
            form = variant;
        }
        if (still) frame.portrait(yaw,w,h);
        else frame.fit(yaw,pitch,w,h);
        // Keep the pose, but follow pack changes while this page stays open.
        return new GuiSkinRenderState(frame.model,MorphTextures.apply(source,palette),0,0,0,
                x,y,x+w,y+h,frame.zoom,g.scissorStack.peek());
    }

    /** Fit the *visible* geometry, not the hitbox. This accounts for antlers, wings and fins,
     * and ignores hidden young/alternate parts or the unused members of a flock. */
    static final class Frame {
        final ModelPart turn, incline, origin;
        final Model.Simple model;
        final boolean flat;
        final Bounds bounds = new Bounds();
        private final float opening;
        private float lastYaw = Float.NaN, lastPitch = Float.NaN;
        private TiltBounds tilts;
        private int width, height;
        private float spanX, spanY;
        float zoom;

        Frame(String animal, String variant) {
            var root = FaunaStudies.build(animal,variant);
            // A low profile shows each rear tusk behind its front neighbour on both sides.
            if ("walrus".equals(animal) && "shiny".equals(variant)) root.yRot += (float)Math.toRadians(30);
            flat = FaunaStudies.flat(animal);
            turn = wrap(root);
            incline = wrap(turn);
            origin = wrap(incline);
            model = new Model.Simple(origin,RenderTypes::entityTranslucent);
            opening = (float)Math.toRadians(bodyPitch(animal,variant));
            incline.xRot = opening;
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

        // A fixed thumbnail only needs the visible extent at its one angle.
        void portrait(float yaw, int w, int h) {
            incline.xRot = opening;
            turn.yRot = flat ? 0f : (float)Math.toRadians(-yaw);
            bounds.reset();
            incline.render(new PoseStack(),bounds,0,0);
            center(w,h,bounds.maxX-bounds.minX,bounds.maxY-bounds.minY);
        }

        void fit(float yaw, int w, int h) { fit(yaw,Float.NaN,w,h); }

        void fit(float yaw, float pitch, int w, int h) {
            if (flat || !Float.isFinite(pitch)) pitch = Float.NaN;
            else pitch = limitPitch(pitch);
            if (lastYaw == yaw && Float.compare(lastPitch,pitch)==0 && w == width && h == height) return;
            if (spanX == 0) measure();
            float fittedHeight = spanY;
            if (Float.isNaN(pitch)) {
                incline.xRot = opening;
            } else {
                if (tilts == null) tilts = new TiltBounds(turn);
                fittedHeight = tilts.height(Math.abs(pitch));
                incline.xRot = (float)Math.toRadians(pitch);
            }
            turn.yRot = flat ? 0f : (float)Math.toRadians(-yaw);
            bounds.reset();
            incline.render(new PoseStack(),bounds,0,0);
            center(w,h,spanX,fittedHeight);
            width = w;
            height = h;
            lastYaw = yaw;
            lastPitch = pitch;
        }

        private void center(int w, int h, float extent, float fittedHeight) {
            if (!(extent>0 && fittedHeight>0 && Float.isFinite(extent) && Float.isFinite(fittedHeight))) {
                throw new IllegalStateException("Empty field guide model");
            }
            zoom = .94f * Math.min(w/extent, h/fittedHeight);
            float centerX = (bounds.maxX+bounds.minX)*.5f, centerY = (bounds.maxY+bounds.minY)*.5f;
            origin.setPos(-16*centerX,16*(VIEW_OFFSET-h/(2*zoom)-centerY),0);
        }
    }

    // Measure only on the first vertical drag per model. Reuse the same 24 yaw samples as the
    // original fit. The opposite yaw supplies negative pitch. No extra passes during a drag.
    private static final class TiltBounds extends Bounds {
        private static final double STEP = Math.PI/12;
        private static final float[] COS = new float[7], SIN = new float[7];
        static {
            for (int i=0;i<7;i++) {
                COS[i] = (float)Math.cos(i*STEP);
                SIN[i] = (float)Math.sin(i*STEP);
            }
        }
        private final float[] low = new float[7], high = new float[7], spans = new float[7];

        TiltBounds(ModelPart turn) {
            var pose = new PoseStack();
            for (int yaw=0;yaw<360;yaw+=15) {
                turn.yRot = (float)Math.toRadians(yaw);
                java.util.Arrays.fill(low,Float.POSITIVE_INFINITY);
                java.util.Arrays.fill(high,Float.NEGATIVE_INFINITY);
                turn.render(pose,this,0,0);
                for (int i=0;i<7;i++) spans[i] = Math.max(spans[i],high[i]-low[i]);
            }
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            for (int i=0;i<7;i++) {
                float projected = y*COS[i] - z*SIN[i];
                low[i] = Math.min(low[i],projected);
                high[i] = Math.max(high[i],projected);
            }
            return this;
        }

        float height(float angle) {
            // Each projection between samples is a positive combination of its neighbors.
            // Applying those weights to their maximum spans conservatively bounds the turn.
            int i = (int)(angle/15);
            double t = Math.toRadians(angle-15*i);
            return (float)((Math.sin(STEP-t)*spans[i]+Math.sin(t)*spans[i+1])/SIN[1]);
        }
    }

    static class Bounds implements VertexConsumer {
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
