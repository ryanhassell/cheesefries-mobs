package org.realisticworldgen.fabric.fauna;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Notes use the same species keys as the field journal, including the minecraft_ prefix.
 * Each habitat lists a few promising places to look.
 * A page conveys knowledge only. Reading one never counts as a sighting. */
public final class FaunaNotes {
    private FaunaNotes() {}

    private record Note(String habitat, String tip, String treats) {}
    private static final Note BLANK = new Note("", "", "");
    private static final Map<String, Note> NOTES = load();

    private static Map<String, Note> load() {
        var notes = new HashMap<String, Note>();
        var source = FaunaNotes.class.getResourceAsStream("/cheesefries-mobs/field-notes.tsv");
        try (var reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(source, "Missing fauna field notes"), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.isBlank() || line.startsWith("#")) continue;
                var parts = line.split("\\t", -1);
                if ((parts.length != 3 && parts.length != 4) || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank())
                    throw new IllegalStateException("Invalid fauna note " + line);
                if (notes.putIfAbsent(parts[0], new Note(parts[1], parts[2], parts.length == 4 ? parts[3] : "")) != null)
                    throw new IllegalStateException("Duplicate fauna note " + parts[0]);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read fauna field notes", e);
        }
        return Map.copyOf(notes);
    }

    private static Note note(String species) {
        return species == null ? BLANK : NOTES.getOrDefault(species, BLANK);
    }

    public static String habitat(String species) { return note(species).habitat(); }
    public static String tip(String species) { return note(species).tip(); }
    public static String treats(String species) { return note(species).treats(); }
}
