package org.realisticworldgen.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.StringJoiner;
import org.realisticworldgen.fabric.fauna.FieldMarks;

/** Personal notes follow the reader's discoveries, never the pages bound into a book. */
final class LocalMarkings {
    private static final Map<String, String> HINTS = load();

    private LocalMarkings() {}

    static String hint(WildlifeDiscoveries.Entry entry) {
        return entry.seen() ? HINTS.getOrDefault(entry.species() + "." + entry.form(), "") : "";
    }

    static String notes(FaunaIndex.Animal animal) {
        var text = new StringJoiner(" ");
        for (var entry : animal.forms()) {
            String hint = hint(entry);
            if (!hint.isEmpty()) text.add(hint);
        }
        return text.toString();
    }

    private static Map<String, String> load() {
        var hints = new HashMap<String, String>();
        try (var stream = LocalMarkings.class.getResourceAsStream("/data/realistic_worldgen/wildlife_local_marks.tsv")) {
            if (stream == null) throw new IllegalStateException("Missing local markings");
            var input = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            for (String line; (line = input.readLine()) != null;) {
                if (line.startsWith("#") || line.isBlank()) continue;
                var row = line.split("\t", -1);
                int dot = row[0].indexOf('.');
                if (row.length != 2 || dot <= 0 || row[1].isBlank())
                    throw new IllegalStateException("Invalid local marking: " + line);
                String form = row[0].substring(dot + 1);
                var mark = FieldMarks.describe(row[0].substring(0, dot), form);
                if (mark == null || mark.lore() || form.equals("shiny") || hints.putIfAbsent(row[0], row[1]) != null)
                    throw new IllegalStateException("Invalid local marking: " + row[0]);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        return Map.copyOf(hints);
    }
}
