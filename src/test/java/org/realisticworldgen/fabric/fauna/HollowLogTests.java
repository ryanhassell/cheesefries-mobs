package org.realisticworldgen.fabric.fauna;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HollowLogTests {
    @Test void drawIsSeededAndIndependentOfVisitOrder() {
        int hits=0,changed=0;
        for(int x=-128;x<128;x++) for(int z=-128;z<128;z++) {
            var p=new BlockPos(x,74,z);
            boolean chosen=HollowLogs.chosen(847,p);
            if(chosen) hits++;
            if(chosen!=HollowLogs.chosen(-4187027328162087371L,p)) changed++;
            assertEquals(chosen,HollowLogs.chosen(847,p.mutable()));
        }
        assertEquals(1.0/6,hits/65536.,.005);
        assertTrue(changed>16000);
    }

    static JsonObject resource(String path)throws IOException {
        try(var stream=HollowLogTests.class.getResourceAsStream("/"+path+".json")) {
            assertNotNull(stream,path);
            return JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void shellAndCollisionAgreeOnAnOpenTenPixelBore()throws IOException {
        var model=resource("assets/realistic_worldgen/models/block/hollow_log");
        boolean[][] covered=new boolean[16][16];
        for(var value:model.getAsJsonArray("elements")) {
            var part=value.getAsJsonObject();
            var from=part.getAsJsonArray("from");
            var to=part.getAsJsonArray("to");
            assertEquals(0,from.get(1).getAsInt());
            assertEquals(16,to.get(1).getAsInt());
            for(int x=from.get(0).getAsInt();x<to.get(0).getAsInt();x++)
                for(int z=from.get(2).getAsInt();z<to.get(2).getAsInt();z++) {
                    assertFalse(covered[x][z]);
                    covered[x][z]=true;
                }
        }
        for(int x=0;x<16;x++)for(int z=0;z<16;z++)
            assertEquals(x<3||x>=13||z<3||z>=13,covered[x][z]);
    }

    @Test void everyWoodHasAPlaceableItemAndDropsItself()throws IOException {
        var assets="assets/realistic_worldgen/";
        var language=resource(assets+"lang/en_us");
        for(var wood:List.of("spruce","oak","jungle","poplar","birch")) {
            var key="hollow_"+wood+"_log";
            var model="realistic_worldgen:block/"+key;
            assertTrue(language.has("block.realistic_worldgen."+key));
            var item=resource(assets+"items/"+key);
            assertEquals(model,item.getAsJsonObject("model").get("model").getAsString());
            var textures=resource(assets+"models/block/"+key).getAsJsonObject("textures");
            assertEquals("minecraft:block/"+wood+"_log",textures.get("bark").getAsString());
            assertEquals("minecraft:block/"+wood+"_log_top",textures.get("end").getAsString());
            var variants=resource(assets+"blockstates/"+key).getAsJsonObject("variants");
            for(String axis:List.of("x","y","z"))
                assertEquals(model,variants.getAsJsonObject("axis="+axis).get("model").getAsString());
            assertEquals(90,variants.getAsJsonObject("axis=x").get("y").getAsInt());
            assertEquals(90,variants.getAsJsonObject("axis=z").get("x").getAsInt());
            var loot=resource("data/realistic_worldgen/loot_table/blocks/"+key);
            var entries=loot.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries");
            assertEquals("realistic_worldgen:"+key,entries.get(0).getAsJsonObject().get("name").getAsString());
        }
    }
}
