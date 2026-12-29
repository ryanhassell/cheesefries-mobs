package org.realisticworldgen.fabric.fauna;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class BaseMarkingTests {
    @Test void migrationAndBirthAgreeOnEverySingleBaseMarking() {
        WildlifeMorphs.forms().forEach((species, forms) -> {
            if (species.equals("hippo")) {
                assertEquals(List.of("base", "field_a", "shiny"), forms);
                assertTrue(WildlifeMorphs.hasBaseMarking(species));
                assertEquals("base", FieldMarks.get(species, "field_a").host());
                assertNotNull(RarePattern.get(species));
                // A retired rare slot must not become Freckled pink on an existing hippo.
                for (int slot = Byte.MIN_VALUE; slot <= Byte.MAX_VALUE; slot++) {
                    String expected = slot == 14 ? "shiny" : slot == 9 ? "field_a" : "base";
                    byte decoded = ShinyCharm.hippoCoat((byte)slot);
                    assertEquals(expected, WildlifeMorphs.rolledForm(species, decoded), "hippo slot " + slot);
                }
                return;
            }
            boolean independent = forms.equals(List.of("base", "field_a"));
            assertEquals(independent, WildlifeMorphs.hasBaseMarking(species), species);
            if (independent) {
                assertEquals("base", FieldMarks.get(species, "field_a").host(), species);
                assertNull(RarePattern.get(species), species);
                for (int slot = Byte.MIN_VALUE; slot <= Byte.MAX_VALUE; slot++)
                    assertEquals(slot == ShinyCharm.FRESH_FIELD_A ? "field_a" : "base",
                            WildlifeMorphs.rolledForm(species, (byte)slot), species);
            }
        });
    }
}
