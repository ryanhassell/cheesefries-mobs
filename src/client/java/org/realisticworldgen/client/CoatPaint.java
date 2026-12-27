package org.realisticworldgen.client;

import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.fauna.RarePattern;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs.Palette;

import java.util.Arrays;

/** Compile a tiny ink mask for the source sheet only when its texture is loaded.
 * UV coordinates are authored at the model resolution, not the resource pack resolution.
 * The result is baked with the skin, so rendering a marked mob has no extra draw calls. */
public final class CoatPaint {
    private final int width, height;
    private final int sheetWidth, sheetHeight;
    private final Palette[] inks;
    private final byte[] zones;

    public CoatPaint(Identifier source, Palette palette, int width, int height) {
        // A journal stamp shares the coat's hue but has its own 16x16 illustration, never the animal's UVs.
        this(source, palette, width, height, palette == null || palette.design().isEmpty() || source.getPath().startsWith("textures/item/")
                ? null : RarePattern.get(palette.design()));
    }

    public CoatPaint(Identifier source, Palette palette, int width, int height, RarePattern pattern) {
        this.width = width;
        this.height = height;
        if (pattern == null) {
            sheetWidth = sheetHeight = 0;
            zones = null;
            inks = new Palette[]{palette};
            return;
        }
        sheetWidth = pattern.width();
        sheetHeight = pattern.height();
        zones = new byte[sheetWidth * sheetHeight];
        inks = new Palette[]{palette, pattern.accent(), pattern.trim(), null};
        for (var mark : pattern.marks()) {
            if (!source.getPath().contains(mark.path())) continue;
            for (int y = mark.y(); y < mark.y() + mark.height(); ++y) {
                int offset = y * sheetWidth + mark.x();
                Arrays.fill(zones, offset, offset + mark.width(), (byte) mark.ink());
            }
        }
    }

    /** Leave empty spaces, transparent fins and the original black linework alone.
     * A solid brush stroke sets RGB only. Semi-transparent source skin retains its alpha exactly. */
    public static int stamp(int original, int ground, int stroke) {
        if ((stroke >>> 24) == 0 || (original >>> 24) == 0
                || Math.max(original >> 16 & 255, Math.max(original >> 8 & 255, original & 255)) <= 24) return ground;
        return (original & 0xff000000) | (stroke & 0xffffff);
    }

    /** Shared with the guide renderer. Ink 3 leaves native beaks, eyes, feet and other details intact. */
    public int pixel(int x, int y, int argb) {
        if ((argb >>> 24) == 0) return argb;
        int zone = zones == null ? 0 : zones[(y * sheetHeight / height) * sheetWidth + x * sheetWidth / width];
        return MorphTextures.pixel(argb, inks[zone]);
    }
}
