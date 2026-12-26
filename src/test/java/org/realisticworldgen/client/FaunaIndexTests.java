package org.realisticworldgen.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;
import org.realisticworldgen.fabric.fauna.WildlifePages;

import static org.junit.jupiter.api.Assertions.*;

class FaunaIndexTests {
    private static final String WORLD = "minecraft:overworld";

    private static JsonObject read(String path) throws IOException {
        try (var stream = FaunaIndexTests.class.getResourceAsStream("/data/realistic_worldgen/"+path+".json")) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void theEntireJournalFitsAndEveryFormIsReachable() throws IOException {
        var records = new ArrayList<Entry>();
        for (var key : read("advancement/wildlife/field_guide").getAsJsonObject("criteria").keySet()) {
            int dot = key.indexOf('.');
            records.add(new Entry(key.substring(0,dot), key.substring(dot+1), true, "", 0, 0));
        }
        for (var key : read("advancement/wildlife/rare_sightings").getAsJsonObject("criteria").keySet()) {
            records.add(new Entry(key, "shiny", true, "", 0, 0));
        }
        var index = new FaunaIndex();
        index.refresh(List.copyOf(records),WORLD);
        var visited = new HashSet<Entry>();
        for (int page = 0; page < index.pages(); page++, index.turn(1)) {
            assertEquals(page,index.page());
            for (int slot = 0; slot < FaunaIndex.PAGE; slot++) {
                int i = page*FaunaIndex.PAGE+slot;
                if (i >= index.size()) break;
                index.select(i);
                for (int j = 0; j < index.animal().forms().size(); j++) {
                    index.chooseVariant(j);
                    assertTrue(visited.add(index.entry()));
                }
            }
        }
        assertEquals(new HashSet<>(records),visited);
        assertEquals(index.size(),index.found());
        assertEquals(records.size(),index.formsFound());
        assertEquals(index.pages()-1,index.page());
    }

    @Test void missingOffWorldAndLegacyLocationsNeverBecomeMapTargets() {
        var hidden = new Entry("aardvark","base",false,"",0,0);
        var old = new Entry("beaver","base",true,"",0,0);
        var away = new Entry("beaver","shiny",true,"minecraft:the_nether",10,30);
        var local = new Entry("yak","shiny",true,WORLD,0,0);
        var index = new FaunaIndex();
        index.refresh(List.of(hidden,old,away,local),WORLD);
        assertEquals(local,index.entry());
        assertTrue(FaunaIndex.onMap(local,WORLD));
        assertTrue(List.of(hidden,old,away).stream().noneMatch(e -> FaunaIndex.onMap(e,WORLD)));
        assertEquals(2,index.found());
        assertEquals(3,index.formsFound());
        assertEquals(4,index.totalForms());
        assertFalse(index.at(2).discovered());
        index.select(0);
        assertEquals(old,index.entry());
        index.chooseVariant(-1);
        assertEquals(away,index.entry());
        var found = new Entry("aardvark","base",true,WORLD,15,16);
        index.refresh(List.of(found,old,away,local),WORLD);
        assertEquals(away,index.entry());
        index.refresh(List.of(),WORLD);
        assertTrue(index.empty());
    }

    @Test void firstSightingWhileBrowsingOpensTheDiscoveredForm() {
        String end = "minecraft:the_end";
        var base = new WildlifePages.Row("rift_bound.base", false, "", 0, 0);
        var hidden = new WildlifePages.Row("rift_bound.shiny", false, "", 0, 0);
        var rare = new WildlifePages.Row("rift_bound.shiny", true, end, -47, 32);
        var index = new FaunaIndex();
        var initial = WildlifeDiscoveries.update(List.of(), new WildlifePages(true, List.of(base, hidden)));
        index.refresh(initial, end);
        assertFalse(index.animal().discovered());

        var seen = WildlifeDiscoveries.update(initial, new WildlifePages(false, List.of(rare)));
        index.refresh(seen, end);
        assertEquals("shiny", index.entry().form());
        assertTrue(FaunaIndex.onMap(index.entry(), end));
        assertFalse(FaunaIndex.onMap(index.entry(), WORLD));
        assertEquals(1, index.formsFound());
        assertFalse(index.animal().forms().getFirst().seen());

        // A fresh join and an open book should agree. Preserve deliberate selections thereafter.
        var rejoined = new FaunaIndex();
        rejoined.refresh(WildlifeDiscoveries.update(List.of(), new WildlifePages(true, List.of(base, rare))), end);
        assertEquals(rejoined.entry(), index.entry());
        index.chooseVariant(0);
        index.refresh(seen, WORLD);
        assertEquals("base", index.entry().form());
        assertFalse(index.entry().seen());
    }

    @Test void bookAndFeatherUnlockTheCatalogue() throws IOException {
        String id = "realistic_worldgen:fauna_minecraftia";
        var recipe = read("recipe/fauna_minecraftia");
        assertEquals(id,recipe.getAsJsonObject("result").get("id").getAsString());
        assertEquals(List.of("minecraft:book","minecraft:feather"),recipe.getAsJsonArray("ingredients")
                .asList().stream().map(value -> value.getAsString()).sorted().toList());
        var unlock = read("advancement/recipes/tools/fauna_minecraftia");
        assertEquals(id,unlock.getAsJsonObject("rewards").getAsJsonArray("recipes").get(0).getAsString());
    }
}
