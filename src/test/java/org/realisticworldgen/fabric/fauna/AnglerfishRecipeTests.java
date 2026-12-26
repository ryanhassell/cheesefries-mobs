package org.realisticworldgen.fabric.fauna;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnglerfishRecipeTests {
    private static JsonObject read(String path) throws IOException {
        try (var stream = AnglerfishRecipeTests.class.getResourceAsStream("/data/realistic_worldgen/" + path + ".json")) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void eachCookingMethodUnlocksOnTheRawCatch() throws IOException {
        for (String method : List.of("smelting", "smoking", "campfire_cooking")) {
            String name = "cooked_anglerfish_from_" + method;
            var recipe = read("recipe/" + name);
            assertEquals("minecraft:" + method, recipe.get("type").getAsString());
            assertEquals("realistic_worldgen:raw_anglerfish", recipe.get("ingredient").getAsString());
            assertEquals("realistic_worldgen:cooked_anglerfish", recipe.getAsJsonObject("result").get("id").getAsString());
            checkUnlock(name, "raw_anglerfish");
        }
    }

    @Test void saltingUnlocksEvenIfTheFirstCatchWasAlreadyCooked() throws IOException {
        var recipe = read("recipe/salted_cooked_anglerfish");
        assertEquals(List.of("realistic_worldgen:cooked_anglerfish", "realistic_worldgen:salt"),
                recipe.getAsJsonArray("ingredients").asList().stream().map(v -> v.getAsString()).sorted().toList());
        checkUnlock("salted_cooked_anglerfish", "cooked_anglerfish");
    }

    private static void checkUnlock(String name, String item) throws IOException {
        String id = "realistic_worldgen:" + name;
        var unlock = read("advancement/recipes/food/" + name);
        var criteria = unlock.getAsJsonObject("criteria");
        var pickup = criteria.getAsJsonObject("has_" + item);
        assertEquals("minecraft:inventory_changed", pickup.get("trigger").getAsString());
        var items = pickup.getAsJsonObject("conditions").getAsJsonArray("items");
        assertEquals(1, items.size());
        assertEquals("realistic_worldgen:" + item, items.get(0).getAsJsonObject().get("items").getAsString());
        var known = criteria.getAsJsonObject("has_the_recipe");
        assertEquals("minecraft:recipe_unlocked", known.get("trigger").getAsString());
        assertEquals(id, known.getAsJsonObject("conditions").get("recipes").getAsString());
        var requirements = unlock.getAsJsonArray("requirements");
        assertEquals(1, requirements.size(), "Picking up the ingredient must be sufficient");
        assertEquals(Set.of("has_" + item, "has_the_recipe"),
                Set.copyOf(requirements.get(0).getAsJsonArray().asList().stream().map(v -> v.getAsString()).toList()));
        assertEquals(List.of(id), unlock.getAsJsonObject("rewards").getAsJsonArray("recipes")
                .asList().stream().map(v -> v.getAsString()).toList());
    }
}
