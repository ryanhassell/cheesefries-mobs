package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ExtraCoatsTests {
    @Test void collectionHasStableOrderAndDoesNotClaimOtherSpecies() {
        var catalog = ExtraCoats.catalog();
        assertEquals(List.of("squirrel", "sea_otter", "capybara"), List.copyOf(catalog.keySet()));
        for (var forms : catalog.values()) {
            assertEquals(List.of("base", "warm", "pale", "shiny"), forms);
            assertThrows(UnsupportedOperationException.class, () -> forms.add("new"));
        }
        assertThrows(UnsupportedOperationException.class, catalog::clear);
        assertEquals("base", ExtraCoats.variant("river_otter", new UUID(0, 0)));
    }

    @Test void allAgesAndObserversCanRecoverTheSameFormFromTheUuid() {
        for (String path : ExtraCoats.catalog().keySet()) {
            int[] count = new int[4];
            for (int i = 0; i < 10_000; i++) {
                UUID uuid = new UUID(0x5432_0000_0000_4000L, Long.MIN_VALUE | i);
                String form = ExtraCoats.variant(path, uuid);
                assertEquals(form, ExtraCoats.variant(path, UUID.fromString(uuid.toString())));
                assertEquals(RareCoat.present(uuid), form.equals("shiny"));
                count[ExtraCoats.catalog().get(path).indexOf(form)]++;
            }
            assertEquals(10, count[3]);
            assertTrue(count[0] >= 6900 && count[0] <= 7100);
            for (int i = 1; i < 3; i++) assertTrue(count[i] >= 1400 && count[i] <= 1600);
        }
    }
}
