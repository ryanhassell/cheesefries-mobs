package org.realisticworldgen.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.realisticworldgen.fabric.fauna.FieldMarks;

/** Field evidence for a known real-world shiny. Never consulted by spawn or discovery logic. */
record WildlifeRecord(String kind, String account) {
    private static final Set<String> KINDS = Set.of("sighting", "region", "pattern", "domestic");
    private static final Map<String, WildlifeRecord> ENTRIES = load();

    static WildlifeRecord forEntry(WildlifeDiscoveries.Entry entry) {
        if (!entry.seen() || !"shiny".equals(entry.form())) return null;
        return ENTRIES.get(entry.species());
    }

    String heading() {
        return "record." + kind;
    }

    private static Map<String, WildlifeRecord> load() {
        var entries = new HashMap<String, WildlifeRecord>();
        try (var stream = WildlifeRecord.class.getResourceAsStream("/data/realistic_worldgen/wildlife_records.tsv")) {
            if (stream == null) throw new IllegalStateException("Missing wildlife records");
            var input = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            for (String line; (line = input.readLine()) != null;) {
                if (line.startsWith("#") || line.isBlank()) continue;
                var row = line.split("\t", -1);
                var mark = FieldMarks.get(row[0], "shiny");
                if (row.length != 3 || !KINDS.contains(row[1]) || row[2].isBlank()
                        || mark == null || mark.lore()
                        || entries.putIfAbsent(row[0], new WildlifeRecord(row[1], row[2])) != null) {
                    throw new IllegalStateException("Invalid field record for " + row[0]);
                }
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        return Map.copyOf(entries);
    }
}
