package org.realisticworldgen.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BeetleShellTests {
    private static final Path ROOT=Path.of("src/main/resources");
    private static final Path ASSETS=ROOT.resolve("assets/realistic_worldgen");

    private static JsonObject read(Path path) throws Exception {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    @Test void inventoryModelHasANamedNativeIcon() throws Exception {
        var model=read(ASSETS.resolve("items/beetle_shell.json")).getAsJsonObject("model");
        assertEquals("realistic_worldgen:item/beetle_shell",model.get("model").getAsString());
        var texture=read(ASSETS.resolve("models/item/beetle_shell.json")).getAsJsonObject("textures");
        assertEquals(model.get("model"),texture.get("layer0"));
        assertEquals("Beetle Shell",read(ASSETS.resolve("lang/en_us.json")).get("item.realistic_worldgen.beetle_shell").getAsString());
        var icon=ImageIO.read(ASSETS.resolve("textures/item/beetle_shell.png").toFile());
        assertEquals(16,icon.getWidth());
        assertEquals(16,icon.getHeight());
        assertTrue(icon.getColorModel().hasAlpha());
    }

    @Test void beetleDropsOneShellAtMostAndCetaceansStayEmpty() throws Exception {
        var tables=ROOT.resolve("data/realistic_worldgen/loot_table/entities");
        var pools=read(tables.resolve("dung_beetle.json")).getAsJsonArray("pools");
        assertEquals(1,pools.size());
        var pool=pools.get(0).getAsJsonObject();
        assertEquals(1,pool.get("rolls").getAsInt());
        var entries=pool.getAsJsonArray("entries");
        assertEquals(1,entries.size());
        var entry=entries.get(0).getAsJsonObject();
        assertEquals("realistic_worldgen:beetle_shell",entry.get("name").getAsString());
        var modifiers=entry.getAsJsonArray("modifier");
        assertEquals(1,modifiers.size());
        var count=modifiers.get(0).getAsJsonObject().getAsJsonObject("count");
        assertEquals(0,count.get("min").getAsInt());
        assertEquals(1,count.get("max").getAsInt());
        for(var animal:List.of("sea_otter","whale","beluga","narwhal","orca")) {
            var table=read(tables.resolve(animal+".json"));
            assertTrue(!table.has("pools")||table.getAsJsonArray("pools").isEmpty(),animal);
        }
    }
}
