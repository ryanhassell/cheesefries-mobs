package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ExtraCoatsTests {
    // These are saved byte positions, not indices into the compact active catalog.
    private static final List<String> SLOTS = List.of("base", "warm", "pale", "shiny");

    @Test void collectionHasStableOrderAndDoesNotClaimOtherSpecies() {
        var catalog = ExtraCoats.catalog();
        assertEquals(List.of("squirrel", "sea_otter", "capybara"), List.copyOf(catalog.keySet()));
        catalog.forEach((path, forms) -> {
            assertEquals(WildlifeMorphs.forms().get(path), forms, path);
            assertEquals("base", forms.getFirst(), path);
            assertEquals(SLOTS.stream().filter(key -> key.equals("base") || FieldMarks.get(path, key) != null)
                    .toList(), forms, path);
            assertThrows(UnsupportedOperationException.class, () -> forms.add("new"));
        });
        assertThrows(UnsupportedOperationException.class, catalog::clear);
        assertEquals("base", ExtraCoats.variant("river_otter", new UUID(0, 0)));
        assertEquals("base", ExtraCoats.variant("river_otter", new UUID(0, 85)));
    }

    @Test void ordinarySplitUsesTheWholeUnsignedIdentityBeforeFallback() {
        for (long high : new long[]{0x8000_0000_0000_4000L, 0x4000L}) {
            int[] counts = new int[3];
            // Cancel the version bits. The two runs cover consecutive positive and negative hashes.
            for (int i = 0; i < 100; i++) {
                UUID id = new UUID(high, Long.MIN_VALUE | 0x4000L | i);
                long roll = Integer.toUnsignedLong(id.hashCode()) % 100;
                byte slot = ExtraCoats.ordinary(id);
                assertEquals(roll < 70 ? 0 : roll < 85 ? 1 : 2, slot);
                counts[slot]++;
            }
            assertArrayEquals(new int[]{70, 15, 15}, counts);
        }
    }

    @Test void savedSlotsNeverSlideOverMissingForms() {
        for (var entry : ExtraCoats.catalog().entrySet()) {
            String path = entry.getKey();
            var active = entry.getValue();
            for (int slot = Byte.MIN_VALUE; slot <= Byte.MAX_VALUE; slot++) {
                String name = slot >= 0 && slot < SLOTS.size() ? SLOTS.get(slot) : "base";
                assertEquals(active.contains(name) ? name : "base",
                        WildlifeMorphs.rolledForm(path, (byte) slot), path + " slot " + slot);
            }
        }
    }

    @Test void allAgesAndObserversCanRecoverTheSameFormFromTheUuid() {
        int[] rolls = new int[4];
        for (int i = 0; i < 10_000; i++) {
            UUID uuid = new UUID(0x5432_0000_0000_4000L, Long.MIN_VALUE | i);
            UUID restored = UUID.fromString(uuid.toString());
            boolean rare = i % 1000 == 0;
            assertEquals(rare, RareCoat.present(uuid));
            int slot = rare ? 3 : ExtraCoats.ordinary(uuid);
            assertEquals(slot, ExtraCoats.ordinaryOrRare(uuid));
            rolls[slot]++;
            String requested = SLOTS.get(slot);
            for (var entry : ExtraCoats.catalog().entrySet()) {
                String path = entry.getKey();
                var active = entry.getValue();
                String form = ExtraCoats.variant(path, uuid);
                assertEquals(active.contains(requested) ? requested : "base", form, path);
                assertEquals(rare && active.contains("shiny"), form.equals("shiny"), path);
                assertEquals(form, ExtraCoats.variant(path, restored), path);
            }
        }
        assertEquals(10, rolls[3]);
        assertTrue(rolls[0] >= 6900 && rolls[0] <= 7100);
        for (int i = 1; i < 3; i++) assertTrue(rolls[i] >= 1400 && rolls[i] <= 1600);
    }
}
