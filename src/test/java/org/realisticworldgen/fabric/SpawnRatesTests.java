package org.realisticworldgen.fabric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SpawnRatesTests {
    @TempDir Path dir;

    @Test void firstStartWritesAnExplainedOptIn() throws IOException {
        var file=dir.resolve("config").resolve(SpawnRates.FILE);
        assertFalse(SpawnRates.read(file));
        var defaults=Files.readString(file);
        assertTrue(defaults.contains("customSpawnRates=false"));
        assertTrue(defaults.contains("restart"));
        assertFalse(SpawnRates.read(file));
        assertEquals(defaults,Files.readString(file));
    }

    @Test void onlyExplicitTrueEnablesCustomStock() throws IOException {
        var file=dir.resolve(SpawnRates.FILE);
        for(String text:new String[]{"","unrelated=true","customSpawnRates=false","customSpawnRates=yes",
                "customSpawnRates=1","customSpawnRates=\\u00xyz","customSpawnRates=true # typo"}) {
            Files.writeString(file,text);
            assertFalse(SpawnRates.read(file),text);
            assertEquals(text,Files.readString(file));
        }
        Files.writeString(file,"# server choice\ncustomSpawnRates = TRUE  \n");
        assertTrue(SpawnRates.read(file));
        assertFalse(SpawnRates.read(dir));
    }
}
