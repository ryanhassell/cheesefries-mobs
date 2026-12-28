package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClownfishTests {
    private static final String FISH = "minecraft_tropical_fish";

    @Test void oneExtraAfterTheTwelveNativePatterns() {
        var forms = WildlifeMorphs.forms().get(FISH);
        assertEquals(List.of("kob", "sunstreak", "snooper", "dasher", "brinely", "spotty",
                "flopper", "stripey", "glitter", "blockfish", "betty", "clayfish", "real_a"), forms);
        for (var nativeKey : forms.subList(0,12)) assertNull(WildlifeMorphs.skinPalette(FISH, nativeKey));
        assertEquals("kob", FieldMarks.get(FISH, "real_a").host());
        assertEquals("Broad middle bar", WildlifeMorphs.label(FISH, "real_a"));
        assertEquals(FISH + ".real_a", WildlifeMorphs.skinPalette(FISH, "real_a").design());
        assertNull(RarePattern.get(FISH));
        assertEquals("base", WildlifeMorphs.rolledForm(FISH, ShinyCharm.SHINY));
        assertEquals(1, ShinyCharm.fieldOrdinary(FISH, new UUID(0x46495348L, 6)));
        assertEquals(0, ShinyCharm.fieldOrdinary(FISH, new UUID(0x46495348L, 0)));
        assertEquals(0, ShinyCharm.fieldOrdinary(FISH, new UUID(0x7123, 5364)), "no second slot");
    }

    @Test void noHistoricalAttachmentOrOtherAnimalsBucketCanSupplyTheBar() {
        assertFalse(Clownfish.known(null));
        assertEquals(0, Clownfish.decode(null));
        for (int n = Byte.MIN_VALUE; n <= Byte.MAX_VALUE; n++) {
            byte b = (byte)n;
            assertEquals(n == 12 || n == 13, Clownfish.known(b));
            assertEquals(n == 13 ? 1 : 0, Clownfish.decode(b));
        }
        for (var wire : ShinyCharm.FieldWire.values()) {
            assertEquals(0, wire.decode((byte)12));
            assertEquals(0, wire.decode((byte)13));
        }
        assertEquals(1, ShinyCharm.fieldResult((byte)5), "older field marks elsewhere still work");
    }
}
