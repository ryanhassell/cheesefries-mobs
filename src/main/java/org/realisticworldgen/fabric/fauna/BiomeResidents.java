package org.realisticworldgen.fabric.fauna;

import com.google.gson.stream.JsonReader;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Local wildlife shared by both world types. A named river, outcrop or cave can
 * occupy only a small part of a planet climate cell. Placement still checks the
 * actual water, light, floor or roof at the position chosen by NaturalSpawner. */
final class BiomeResidents {
    private BiomeResidents() {}

    record Habitat(String namespace,Set<String> species) {}
    static final Map<String,Habitat> BIOMES=load("habitats.json");

    static boolean includes(String biome,String id) {
        var habitat=biome==null?null:BIOMES.get(biome);
        return habitat!=null&&habitat.species.contains(id);
    }

    static Map<String,Habitat> load(String file) {
        var input=BiomeResidents.class.getResourceAsStream("/cheesefries-mobs/"+file);
        if(input==null)throw new IllegalStateException("Missing Cheesefries wildlife habitats in "+file);
        var result=new LinkedHashMap<String,Habitat>();
        try(var reader=new JsonReader(new InputStreamReader(input,StandardCharsets.UTF_8))) {
            reader.beginObject();
            while(reader.hasNext()) {
                String key=reader.nextName();
                String[] parts=key.split(":",2);
                if(parts.length!=2||!Set.of("minecraft","realistic_worldgen").contains(parts[0]))
                    throw new IllegalArgumentException("Invalid biome "+key);
                var species=new LinkedHashSet<String>();
                reader.beginArray();
                while(reader.hasNext()) {
                    String id=reader.nextString();
                    if(!species.add(id))throw new IllegalArgumentException("Duplicate "+id+" in "+key);
                }
                reader.endArray();
                if(result.putIfAbsent(parts[1],new Habitat(parts[0],Set.copyOf(species)))!=null)
                    throw new IllegalArgumentException("Duplicate habitat path "+parts[1]);
            }
            reader.endObject();
        } catch(IOException e) {
            throw new IllegalStateException("Could not load Cheesefries wildlife habitats",e);
        }
        return Map.copyOf(result);
    }
}
