package org.realisticworldgen.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BearDenStructureTests {
    private static final String ID="realistic_worldgen:bear_den";

    private InputStream resource(String path) {
        var in=getClass().getResourceAsStream("/data/realistic_worldgen/"+path);
        assertNotNull(in,path);
        return in;
    }

    private JsonObject json(String folder) throws IOException {
        try(var reader=new InputStreamReader(resource(folder+"/bear_den.json"),StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test void structureSetUsesCompactDensWithOneRareFork() throws IOException {
        var set=json("worldgen/structure_set");
        assertEquals(ID,set.getAsJsonArray("structures").get(0).getAsJsonObject().get("structure").getAsString());
        var structure=json("worldgen/structure");
        assertEquals("minecraft:jigsaw",structure.get("type").getAsString());
        assertEquals(ID,structure.get("start_pool").getAsString());
        // Size zero returns before the jigsaw start piece is added to the generated structure.
        assertEquals(1,structure.get("size").getAsInt());
        assertEquals("WORLD_SURFACE_WG",structure.get("project_start_to_heightmap").getAsString());
        assertEquals("#realistic_worldgen:has_structure/bear_den",structure.get("biomes").getAsString());
        assertTrue(structure.getAsJsonObject("spawn_overrides").entrySet().isEmpty());
        var biomes=json("tags/worldgen/biome/has_structure").getAsJsonArray("values");
        assertFalse(biomes.isEmpty());
        for(var biome:biomes) assertTrue(biome.getAsString().startsWith("minecraft:"));
        var pool=json("worldgen/template_pool").getAsJsonArray("elements");
        var weights=new HashMap<String,Integer>();
        for(var entry:pool) {
            var variant=entry.getAsJsonObject();
            var name=variant.getAsJsonObject("element").get("location").getAsString();
            assertNull(weights.put(name,variant.get("weight").getAsInt()));
        }
        assertEquals(java.util.Map.of(ID,14,ID+"_hook",12,ID+"_bank",12,ID+"_fork",2),weights);
    }

    @Test void compactShapesHaveAReachableDarkRestingPocket() throws IOException {
        checkDen("",6,7,1,false);
        checkDen("_hook",2,7,4,false);
        checkDen("_bank",7,6,1,false);
        checkDen("_fork",7,8,2,true);
    }

    private void checkDen(String suffix,int x,int z,int entrance,boolean fork) throws IOException {
        var blocks=new HashMap<BlockPos,String>();
        try(var input=resource("structure/bear_den"+suffix+".nbt")) {
            var data=NbtIo.readCompressed(input,NbtAccounter.create(1_000_000));
            var size=data.getList("size").orElseThrow();
            int area=size.getInt(0).orElseThrow()*size.getInt(2).orElseThrow();
            assertTrue(area<=(fork?110:81),suffix);
            assertTrue(data.getList("entities").orElseThrow().isEmpty());
            var names=data.getList("palette").orElseThrow();
            var entries=data.getList("blocks").orElseThrow();
            for(int i=0;i<entries.size();i++) {
                var b=entries.getCompoundOrEmpty(i);
                var pos=b.getList("pos").orElseThrow();
                var at=new BlockPos(pos.getInt(0).orElseThrow(),pos.getInt(1).orElseThrow(),pos.getInt(2).orElseThrow());
                var id=names.getCompoundOrEmpty(b.getInt("state").orElseThrow()).getString("id").orElseThrow();
                assertTrue(id.startsWith("minecraft:"),id);
                assertNull(blocks.put(at,id.substring("minecraft:".length())));
            }
        }
        assertEquals(1,Collections.frequency(blocks.values(),"bone_block"));
        assertTrue(Set.of(1,2).contains(Collections.frequency(blocks.values(),"brown_wool")));
        assertTrue(blocks.containsValue("moss_block"));
        var bed=new BlockPos(x,2,z);
        assertTrue(Set.of("dirt","gravel").contains(blocks.get(bed.below())));
        assertTrue(Set.of("stone","grass_block","dirt","moss_block","andesite").contains(blocks.get(bed.above(2))));
        assertEquals(3,Direction.Plane.HORIZONTAL.stream().filter(d->"stone".equals(blocks.get(bed.relative(d)))).count());

        // Follow all walkable cells from the back pocket. Check the first opening to sky.
        var distance=new HashMap<BlockPos,Integer>();
        var queue=new ArrayDeque<BlockPos>();
        queue.add(bed);
        distance.put(bed,0);
        while(!queue.isEmpty()) {
            var p=queue.remove();
            assertNotNull(blocks.get(p.below()));
            assertEquals("air",blocks.get(p));
            assertEquals("air",blocks.get(p.above()));
            if(!blocks.containsKey(p.above(2))) assertTrue(distance.get(p)>=8,"Too close to daylight");
            for(var d:Direction.Plane.HORIZONTAL) {
                var q=p.relative(d);
                if("air".equals(blocks.get(q))&&distance.putIfAbsent(q,distance.get(p)+1)==null) queue.add(q);
            }
        }
        assertTrue(distance.containsKey(new BlockPos(entrance,2,0)));
        assertTrue(distance.containsKey(new BlockPos(entrance+1,2,0)));
        assertEquals(blocks.entrySet().stream().filter(e->e.getKey().getY()==2&&e.getValue().equals("air")).count(),distance.size());
        assertTrue(distance.size()<=(fork?32:21),suffix);
        // Count the connected areas of raised ceiling, one per room.
        var tall=new java.util.HashSet<BlockPos>();
        for(var cell:distance.keySet()) if("air".equals(blocks.get(cell.above(2)))) {
            tall.add(cell);
            for(var dir:Direction.Plane.HORIZONTAL) assertNotNull(blocks.get(cell.above(2).relative(dir)));
        }
        int chambers=0;
        while(!tall.isEmpty()) {
            chambers++;
            var first=tall.iterator().next();
            tall.remove(first);
            queue.add(first);
            while(!queue.isEmpty()) {
                var cell=queue.remove();
                for(var dir:Direction.Plane.HORIZONTAL) if(tall.remove(cell.relative(dir))) queue.add(cell.relative(dir));
            }
        }
        assertEquals(fork?2:1,chambers,suffix);
    }
}
