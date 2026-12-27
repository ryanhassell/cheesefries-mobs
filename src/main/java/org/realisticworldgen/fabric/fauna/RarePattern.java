package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.fauna.WildlifeMorphs.Palette;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** A coat is described on the animal's own UV sheet. Rectangles are stamped in order.
 * Store the art separately from variant selection so repainting a coat can't reroll a saved animal. */
public record RarePattern(String label, Palette body, Palette accent, Palette trim,
                          int width, int height, List<Mark> marks) {
    public record Mark(String path, int x, int y, int width, int height, int ink) {}

    private static final Map<String, RarePattern> PATTERNS = load();

    public static RarePattern get(String species) {
        return PATTERNS.get(species);
    }

    static void verify(Map<String, List<String>> species) {
        for (String key : PATTERNS.keySet()) {
            if (!species.getOrDefault(key, List.of()).contains("shiny")) {
                throw new IllegalStateException("Pattern without a rare form for " + key);
            }
        }
    }

    private static Map<String, RarePattern> load() {
        var result = new HashMap<String, RarePattern>();
        var file = RarePattern.class.getResourceAsStream("/data/realistic_worldgen/wildlife_markings.tsv");
        try (var lines = new BufferedReader(new InputStreamReader(Objects.requireNonNull(file), StandardCharsets.UTF_8))) {
            int number = 0;
            for (String line; (line = lines.readLine()) != null; ) {
                ++number;
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] fields = line.split("\t", -1);
                try {
                    if (result.putIfAbsent(fields[0], parse(fields)) != null) throw new IllegalArgumentException("duplicate");
                } catch (IllegalArgumentException ex) {
                    throw new IllegalStateException("Invalid wildlife_markings.tsv line " + number + " (" + fields[0] + ")", ex);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Map.copyOf(result);
    }

    static RarePattern parse(String[] f) {
        if (f.length != 8 || !f[0].matches("[a-z0-9_]+") || f[1].isBlank()) {
            throw new IllegalArgumentException("Expected a species, label, three ramps, dimensions and marks");
        }
        int width = Integer.parseInt(f[5]), height = Integer.parseInt(f[6]);
        if (width <= 0 || width > 1024 || height <= 0 || height > 1024) throw new IllegalArgumentException("UV size");
        var marks = new java.util.ArrayList<Mark>();
        for (String token : f[7].trim().split(" +")) {
            int separator = token.indexOf(':');
            String path = separator < 0 ? "" : token.substring(0, separator);
            var parts = token.substring(separator + 1).split(",", -1);
            if (parts.length != 5) throw new IllegalArgumentException(token);
            int x = Integer.parseInt(parts[0]), y = Integer.parseInt(parts[1]);
            int w = Integer.parseInt(parts[2]), h = Integer.parseInt(parts[3]), ink = Integer.parseInt(parts[4]);
            if (x < 0 || y < 0 || w <= 0 || h <= 0 || x > width - w || y > height - h || ink < 0 || ink > 3) {
                throw new IllegalArgumentException("Out of bounds " + token);
            }
            marks.add(new Mark(path, x, y, w, h, ink));
        }
        return new RarePattern(f[1], ramp(f[2], f[0]), ramp(f[3], ""), ramp(f[4], ""), width, height, List.copyOf(marks));
    }

    private static Palette ramp(String token, String design) {
        String[] stops = token.split(",", -1);
        if (stops.length != 4) throw new IllegalArgumentException(token);
        int strength = Integer.parseInt(stops[3]);
        if (strength < 0 || strength > 100) throw new IllegalArgumentException(token);
        return new Palette(color(stops[0]), color(stops[1]), color(stops[2]), strength, design);
    }

    private static int color(String value) {
        if (value.length() != 6) throw new IllegalArgumentException(value);
        int rgb = Integer.parseUnsignedInt(value, 16);
        if (rgb > 0xffffff) throw new IllegalArgumentException(value);
        return rgb;
    }
}
