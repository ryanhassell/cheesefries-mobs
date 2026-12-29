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

    @Test void handFeedingUsesTheAnimalsOwnTrustRules() {
        var key = "sugar_glider";
        var treats = FaunaNotes.treats(key).toLowerCase(java.util.Locale.ROOT);
        for (var food : Set.of("apple", "melon slice", "honeycomb", "bottled honey", "sweet", "glow berries", "most flowers"))
            assertTrue(treats.contains(food), food);
        assertFalse(treats.contains("golden dandelion"));
        var tip = FaunaNotes.tip(key);
        assertEquals(6, Math.ceilDiv(org.realisticworldgen.fabric.SugarGlider.TRUST_TAME,
                org.realisticworldgen.fabric.SugarGlider.TRUST_PER_FEED));
        assertTrue(tip.contains("six treats") && tip.contains("Stand still") && tip.contains("Skip golden dandelions"));
        var hedgehog = FaunaNotes.tip("hedgehog");
        assertTrue(hedgehog.contains("One treat") && hedgehog.contains("stick") && hedgehog.contains("follow"));
    }

    @Test void smallCompanionHabitatAndGesturesAreSeparateFromTamingFoods() {
        var pika = "american_pika";
        assertTrue(VanillaHabitats.accepts(pika, "jagged_peaks"));
        assertTrue(FaunaNotes.habitat(pika).contains("peaks"));
        assertEquals("Wheat or dandelion", FaunaNotes.treats(pika));
        var tip = FaunaNotes.tip(pika);
        assertTrue(tip.contains("three treats") && tip.contains("Crouch") && tip.contains("poppy") && tip.contains("cornflower"));
        var panda = "red_panda";
        assertTrue(VanillaHabitats.accepts(panda, "windswept_forest"));
        assertTrue(FaunaNotes.habitat(panda).contains("windswept forest"));
        assertTrue(FaunaNotes.tip(panda).contains("walk") && FaunaNotes.tip(panda).contains("three treats"));
    }

    @Test void barnOwlSearchWindowIsDistinctFromFeeding() {
        assertTrue(FaunaTwoRows.Gate.twilightOrNight(18000));
        assertFalse(FaunaTwoRows.Gate.twilightOrNight(6000));
        var barn = FaunaNotes.tip("barn_owl");
        assertTrue(barn.contains("dusk to dawn") && barn.contains("perched"));
        assertTrue(barn.contains("three treats"));
        assertEquals("Raw chicken, raw rabbit", FaunaNotes.treats("barn_owl"));
        assertTrue(FaunaNotes.treats("burrowing_owl").isEmpty());
    }

    @Test void snowyOwlNotesCoverSnowAndDryShoulderPickup() {
        var snow = "snowy_owl";
        for (var biome : Set.of("snowy_plains", "snowy_slopes")) {
            assertTrue(BiomeResidents.includes(biome, snow));
            assertTrue(FaunaNotes.habitat(snow).toLowerCase(java.util.Locale.ROOT).contains(biome.replace('_', ' ')));
        }
        assertTrue(CompanionShoulder.supports(snow));
        assertEquals(FaunaNotes.treats("barn_owl"), FaunaNotes.treats(snow));
        var tip = FaunaNotes.tip(snow);
        assertTrue(tip.contains("three treats") && tip.contains("dry ground"));
        assertFalse(tip.contains("dusk"));
    }

    @Test void squirrelBondingIsSeparateFromShoulderPickup() {
        var key = "squirrel";
        assertTrue(BiomeResidents.includes("birch_forest", key));
        assertTrue(FaunaNotes.habitat(key).contains("birch"));
        assertEquals("Pumpkin seeds, oak sapling, apple or spruce cone", FaunaNotes.treats(key));
        assertTrue(CompanionShoulder.supports(key));
        var tip = FaunaNotes.tip(key);
        assertTrue(tip.contains("three treats") && tip.contains("outside its hollow"));
        assertTrue(tip.contains("Stand") && tip.contains("finish before a shoulder ride"));
    }

    @Test void obsoletePagesHaveNoInventedNotes() {
        assertEquals("", FaunaNotes.habitat("removed_species"));
        assertEquals("", FaunaNotes.tip("removed_species"));
        assertEquals("", FaunaNotes.treats("removed_species"));
    }
}
