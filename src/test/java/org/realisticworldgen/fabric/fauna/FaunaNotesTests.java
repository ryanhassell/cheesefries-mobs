package org.realisticworldgen.fabric.fauna;

import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FaunaNotesTests {
    @Test void everyAnimalHasShortFieldNotes() {
        var species = WildlifeMorphs.forms().keySet();
        assertFalse(species.isEmpty());
        for (String key : species) {
            var habitat = FaunaNotes.habitat(key);
            var tip = FaunaNotes.tip(key);
            assertFalse(habitat.isBlank(), key);
            assertFalse(tip.isBlank(), key);
            assertTrue(habitat.length() <= 60, key);
            assertTrue(tip.length() <= 90, key);
            assertTrue(FaunaNotes.treats(key).length() <= 90, key);
        }
    }

    @Test void treatsAreForCompanionsRatherThanEveryAnimalWithABreedingDiet() {
        var companions = Set.of("american_pika", "barn_owl", "black_bear", "brown_bear", "hedgehog",
                "lesser_egyptian_jerboa", "red_panda", "sable", "snowshoe_hare", "snowy_owl",
                "squirrel", "stoat", "sugar_glider", "yak", "minecraft_cat", "minecraft_donkey",
                "minecraft_horse", "minecraft_llama", "minecraft_mule", "minecraft_nautilus",
                "minecraft_parrot", "minecraft_trader_llama", "minecraft_wolf");
        var notes = WildlifeMorphs.forms().keySet().stream()
                .filter(key -> !FaunaNotes.treats(key).isBlank()).collect(Collectors.toSet());
        assertEquals(companions, notes);
        assertTrue(FaunaNotes.tip("minecraft_skeleton_horse").contains("already tame"));
        assertTrue(FaunaNotes.treats("minecraft_nautilus").contains("Pufferfish"));
        assertTrue(FaunaNotes.treats("black_bear").contains("Honeycomb"));
        assertFalse(FaunaNotes.treats("brown_bear").contains("bottle"));
    }

    @Test void blindSquatLobsterPointsToPoolHabitatsOnBothWorldTypes() {
        var key = "squat_lobster";
        var habitat = FaunaNotes.habitat(key).toLowerCase(java.util.Locale.ROOT);
        for (var biome : Set.of("volcanic_depths", "sulfur_caves")) {
            assertTrue(BiomeResidents.includes(biome, key));
            assertTrue(habitat.contains(biome.replace('_', ' ')), biome);
        }
        // Tube bores drain. A possible sheltered exception is a poor search destination.
        assertFalse(habitat.contains("lava tubes"));
        assertTrue(VanillaHabitats.accepts(key, "dripstone_caves"));
        var tip = FaunaNotes.tip(key).toLowerCase(java.util.Locale.ROOT);
        assertTrue(tip.contains("dripstone") && tip.contains("still"));
    }

    @Test void sableBreedingExplainsHowToAvoidGivingAnotherTreat() {
        var tip = FaunaNotes.tip("sable").toLowerCase(java.util.Locale.ROOT);
        assertTrue(tip.contains("three treats"));
        assertTrue(tip.contains("sneak") || tip.contains("crouch"), "Ordinary feeding heals instead of breeding");
        assertTrue(tip.contains("raw chicken") && tip.contains("follow"));
    }

    @Test void obsoletePagesHaveNoInventedNotes() {
        assertEquals("", FaunaNotes.habitat("removed_species"));
        assertEquals("", FaunaNotes.tip("removed_species"));
        assertEquals("", FaunaNotes.treats("removed_species"));
    }
}
