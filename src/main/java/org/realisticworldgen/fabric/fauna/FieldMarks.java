package org.realisticworldgen.fabric.fauna;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The art, label, scientific reference and eligible underlying appearance travel together.
 * Minecraft's own skins have no entries. Field notes never contain presentation codes.
 */
public record FieldMarks(String host, String label, String note, String reference, boolean lore, String taxon, boolean relative) {
    private static final Map<String, FieldMarks> ALL = load(false);
    private static final Map<String, FieldMarks> ORIGINALS = load(true);

    /** The book can describe older built-in forms without adding them to either roll. */
    public static FieldMarks describe(String species, String form) {
        String key = species + "." + form;
        var mark = ALL.get(key);
        return mark == null ? ORIGINALS.get(key) : mark;
    }

    public static FieldMarks get(String species, String form) {
        return ALL.get(species + "." + form);
    }

    // New rolls on a species with multiple natural appearances are intentionally scoped.
    // A silver red fox cannot appear on a snow fox, or a foreign data pack's skin.
    static String register(String species, List<String> forms, boolean generated) {
        boolean vanilla = species.startsWith("minecraft_");
        String host = null;
        for (String key : forms) {
            boolean extra = key.equals("shiny") || key.equals("field_a") || (vanilla ? key.equals("real_a") || key.equals("real_b")
                    : generated && !key.equals("base"));
            var marks = get(species, key);
            if (extra != (marks != null)) {
                throw new IllegalStateException("Missing or misplaced field note for " + species + "." + key);
            }
            if (!extra) continue;
            String target = marks.host;
            for (String source : target.split(",", -1)) {
                if (!source.equals("*") && (!forms.contains(source) || get(species, source) != null)) {
                    throw new IllegalStateException("Unrecognized underlying appearance " + source);
                }
            }
            if ((vanilla && (marks.lore || target.equals("*") || target.contains(",")))
                    || (host != null && !host.equals(target))) {
                throw new IllegalStateException("Invalid source appearance for " + species + "." + key);
            }
            host = target;
        }
        return host;
    }

    static void verify(Map<String, List<String>> forms) {
        for (String key : ORIGINALS.keySet()) {
            if (ALL.containsKey(key) || key.startsWith("minecraft_") || key.endsWith(".shiny"))
                throw new IllegalStateException("Invalid built-in field reference " + key);
        }
        verifyKeys(forms, ALL);
        verifyKeys(forms, ORIGINALS);
    }

    private static void verifyKeys(Map<String, List<String>> forms, Map<String, FieldMarks> records) {
        for (String key : records.keySet()) {
            int dot = key.indexOf('.');
            if (!forms.getOrDefault(key.substring(0, dot), List.of()).contains(key.substring(dot + 1))) {
                throw new IllegalStateException("Unknown appearance " + key);
            }
        }
    }

    private static Map<String, FieldMarks> load(boolean original) {
        var result = new HashMap<String, FieldMarks>();
        var resource = original ? "wildlife_studies.tsv" : "wildlife_appearances.tsv";
        var file = FieldMarks.class.getResourceAsStream("/data/realistic_worldgen/" + resource);
        try (var lines = new BufferedReader(new InputStreamReader(Objects.requireNonNull(file), StandardCharsets.UTF_8))) {
            for (String line; (line = lines.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] row = line.split("\t", -1);
                if (row.length != 6 || !row[0].matches("[a-z0-9_]+\\.[a-z0-9_]+")
                        || row[3].isBlank() || row[4].isBlank()) throw new IllegalStateException(line);
                boolean lore = row[1].equals("lore");
                boolean group = row[1].equals("relative");
                boolean kind = original ? group || row[1].equals("natural") || row[1].equals("domestic")
                        : lore || row[1].equals("field");
                if (!kind || row[2].isBlank() || (lore ? !row[5].equals("-") : !source(row[5]))) {
                    throw new IllegalStateException("Unreferenced field note " + row[0]);
                }
                var marks = new FieldMarks(original ? row[0].substring(row[0].indexOf('.') + 1) : row[2],
                        row[3], row[4], row[5], lore, original ? row[2] : "", group);
                if (result.putIfAbsent(row[0], marks) != null) throw new IllegalStateException("Duplicate " + row[0]);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return Map.copyOf(result);
    }

    private static boolean source(String reference) {
        var uri = URI.create(reference);
        return uri.getHost() != null && uri.getRawUserInfo() == null && ("https".equals(uri.getScheme())
                || "http".equals(uri.getScheme()));
    }
}
