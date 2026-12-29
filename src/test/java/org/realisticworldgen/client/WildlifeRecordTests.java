package org.realisticworldgen.client;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;
import org.realisticworldgen.fabric.fauna.FieldMarks;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

import static org.junit.jupiter.api.Assertions.*;

class WildlifeRecordTests {
    private static Entry entry(String name, String form, boolean seen) {
        return new Entry(name, form, seen, "", 0, 0);
    }

    @Test void exactlyTheDiscoveredRealShiniesHaveLocalizedEvidence() throws IOException {
        try (var in = getClass().getResourceAsStream("/assets/realistic_worldgen/lang/en_us.json")) {
            assertNotNull(in);
            var language = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            int actual = 0;
            for (var pair : WildlifeMorphs.forms().entrySet()) {
                String id = pair.getKey();
                for (String form : pair.getValue()) {
                    assertNull(WildlifeRecord.forEntry(entry(id, form, false)), id);
                    var record = WildlifeRecord.forEntry(entry(id, form, true));
                    if (!"shiny".equals(form) || FieldMarks.get(id, form).lore()) {
                        assertNull(record, id + "." + form);
                        continue;
                    }
                    assertNotNull(record, id);
                    assertTrue(language.has("gui.realistic_worldgen.fauna." + record.heading()), id);
                    assertFalse(record.account().isBlank(), id);
                    assertTrue(record.account().length() <= 144, id);
                    actual++;
                }
                if (!pair.getValue().contains("shiny")) {
                    assertNull(WildlifeRecord.forEntry(entry(id, "shiny", true)), id);
                }
            }
            assertTrue(actual > 0);
        }
    }

    @Test void narwhalStudyAppearsOnlyAfterSeeingTwoTusks() {
        assertNull(WildlifeRecord.forEntry(entry("narwhal", "shiny", false)));
        assertNull(WildlifeRecord.forEntry(entry("narwhal", "base", true)));
        assertNull(WildlifeRecord.forEntry(entry("narwhal", "field_a", true)));
        var study = WildlifeRecord.forEntry(entry("narwhal", "shiny", true));
        assertEquals("pattern", study.kind());
        assertTrue(study.account().contains("Greenland"));
        assertTrue(study.account().contains("2025"));
    }

    @Test void maraRiverRecordIsPrivateUntilThisSpecificRareIsSeen() {
        assertNull(WildlifeRecord.forEntry(entry("hippo", "shiny", false)));
        assertNull(WildlifeRecord.forEntry(entry("hippo", "field_a", true)));
        var account = WildlifeRecord.forEntry(entry("hippo", "shiny", true));
        assertEquals("sighting", account.kind());
        assertTrue(account.account().contains("Mara River"));
        assertTrue(account.account().contains("2010"));
    }

    @Test void fieldNotesKeepTheWholeTooltipFrameOnTheSmallestPage() {
        // At x 176 a 132-wide note fits exactly up to x 320, leaving no room for its border.
        for (int x = 173; x <= 296; x++) {
            for (int w = 1; w <= Math.min(x - 20, 220); w++) {
                for (int y : new int[]{110,153,172,186}) {
                    int h = y >= 172 ? 88 : 58;
                    var box = FaunaMinecraftiaScreen.FIELD_NOTE_POSITION.positionTooltip(320,240,x,y,w,h);
                    assertTrue(box.x() >= 4 && box.x() + w <= 316);
                    assertTrue(box.y() >= 4 && box.y() + h <= 236);
                    assertTrue(box.x() >= x + 12 || box.x() + w <= x - 12);
                }
            }
        }
    }

    @Test void sightingsRemainDistinctFromRegionalAndDomesticPatterns() {
        assertEquals("region", WildlifeRecord.forEntry(entry("garter_snake", "shiny", true)).kind());
        assertEquals("pattern", WildlifeRecord.forEntry(entry("lynx", "shiny", true)).kind());
        assertEquals("sighting", WildlifeRecord.forEntry(entry("beaver", "shiny", true)).kind());
        assertEquals("domestic", WildlifeRecord.forEntry(entry("minecraft_cow", "shiny", true)).kind());
        assertNull(WildlifeRecord.forEntry(entry("minecraft_cow", "temperate", true)));
        assertNull(WildlifeRecord.forEntry(entry("geode_mimic", "shiny", true)));
    }

    @Test void onlyTheirOwnRareEntriesRevealTheZooCalfAndThePacificWalrus() {
        for (var species : java.util.List.of("walrus", "giraffe")) {
            assertNull(WildlifeRecord.forEntry(entry(species, "shiny", false)));
            assertNull(WildlifeRecord.forEntry(entry(species, "base", true)));
            var record = WildlifeRecord.forEntry(entry(species, "shiny", true));
            assertEquals("sighting", record.kind());
            if (species.equals("giraffe")) {
                assertTrue(record.account().contains("Kipekee") && record.account().contains("Brights Zoo"));
                assertNull(WildlifeRecord.forEntry(entry(species, "warm", true)));
            } else assertTrue(record.account().contains("Pacific walrus") && record.account().contains("Figure 94"));
        }
    }
}
