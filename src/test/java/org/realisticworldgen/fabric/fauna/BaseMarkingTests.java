package org.realisticworldgen.fabric.fauna;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class BaseMarkingTests {
    @Test void migrationAndBirthAgreeOnEverySingleBaseMarking() {
        WildlifeMorphs.forms().forEach((species, forms) -> {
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
