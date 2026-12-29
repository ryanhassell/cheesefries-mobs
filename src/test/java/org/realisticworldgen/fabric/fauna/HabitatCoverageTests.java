package org.realisticworldgen.fabric.fauna;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

class HabitatCoverageTests {
    private static Set<String> paths(String namespace) {
        var paths=new TreeSet<String>();
        BiomeResidents.BIOMES.forEach((path,habitat)->{
            if(habitat.namespace().equals(namespace))paths.add(path);
        });
        return paths;
    }

    private Set<String> tagPaths(String dimension) throws IOException {
        var tag="/data/minecraft/tags/worldgen/biome/is_"+dimension+".json";
        var input=getClass().getResourceAsStream(tag);
        assertNotNull(input,tag);
        var expected=new TreeSet<String>();
        try(var reader=new InputStreamReader(input,StandardCharsets.UTF_8)) {
            for(var id:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("values"))
                expected.add(id.getAsString().replaceFirst("^minecraft:",""));
        }
        return expected;
    }

    @Test void coversTheInstalledMinecraftOverworldTag() throws IOException {
        assertEquals(tagPaths("overworld"),paths("minecraft"));
    }

    @Test void everyModdedGuideSpeciesHasABiomeInItsDimension() throws IOException {
        var expected=new TreeSet<String>();
        for(String key:WildlifeMorphs.forms().keySet()) {
            var id=WildlifeMorphs.speciesId(key);
            if(id.getNamespace().equals("realistic_worldgen"))expected.add(id.getPath());
        }
        // The resident table is a subset. Some species use stock or site checks
        // on planets, with separate ordinary-biome choices in standard worlds.
        var overworld=tagPaths("overworld");
        var routes=new TreeSet<String>();
        for(String id:VanillaHabitats.ids()) {
            assertTrue(overworld.stream().anyMatch(biome->VanillaHabitats.accepts(id,biome)),
                    id+" has no standard Overworld biome");
            routes.add(id);
        }
        DimensionWildlife.NETHER.values().forEach(row->routes.addAll(row.species()));
        DimensionWildlife.END.values().forEach(row->routes.addAll(row.species()));
        assertEquals(expected,routes);
    }

    @Test void localCoatsKeepResidentsInTheirPreferredBiomes() {
        // A stock domain and a named resident are separate routes. In particular,
        // montane woodland can resolve to Windswept Forest outside boar stock.
        assertTrue(BiomeResidents.includes("windswept_forest","wild_boar"));
        assertTrue(BiomeResidents.includes("savanna","wildebeest"));
        for(String jungle:Set.of("jungle","sparse_jungle","bamboo_jungle"))
            assertTrue(BiomeResidents.includes(jungle,"spider_monkey"),jungle);
    }

    @Test void dimensionRostersMatchVanillaAndStaySeparate() throws IOException {
        assertEquals(tagPaths("nether"),DimensionWildlife.NETHER.keySet());
        assertEquals(tagPaths("end"),DimensionWildlife.END.keySet());
        var nether=Set.of("pyre_wisp","furnace_maw","geode_mimic","soul_lantern","basalt_sentinel");
        var end=Set.of("veilwing","astral_bell","chorus_oracle","rift_bound","star_weaver");
        DimensionWildlife.NETHER.forEach((biome,row)->{
            assertEquals("minecraft",row.namespace());
            assertEquals(nether,row.species(),biome);
        });
        DimensionWildlife.END.forEach((biome,row)->{
            assertEquals("minecraft",row.namespace());
            assertEquals(end,row.species(),biome);
        });
        for(String id:VanillaHabitats.ids())assertFalse(end.contains(id)||nether.contains(id),id);
        for(String id:Set.of("lava_lizard","smoldered","embered"))
            assertTrue(BiomeResidents.includes("volcanic_depths",id),id);
    }

    @Test void coversActiveNamedBiomesEvenWhenTheyAreOutsideTheOverworldTag() throws IOException {
        var actual=paths("realistic_worldgen");
        assertEquals(63,actual.size());
        for(String old:Set.of("fairy_chimneys","muddy_river","blackwater_river","clear_river","meltwater_river","tufa_river"))
            assertFalse(actual.contains(old),old);
        // Biomes is optional in a standalone checkout. In a workspace, also
        // compare against the actual pack, including untagged volcanic biomes.
        var folder=Path.of("../cheesefries-biomes/src/main/resources/data/realistic_worldgen/worldgen/biome");
        if(!Files.isDirectory(folder))return;
        var expected=new TreeSet<String>();
        try(var files=Files.list(folder)) {
            files.map(p->p.getFileName().toString()).filter(n->n.endsWith(".json"))
                    .map(n->n.substring(0,n.length()-5)).forEach(expected::add);
        }
        expected.remove("fairy_chimneys");
        assertEquals(expected,actual);
    }

    @Test void eachBiomeHasAtLeastFiveDistinctResidentSpecies() {
        var seen=new HashSet<String>();
        int pairs=0;
        for(var row:BiomeResidents.BIOMES.entrySet()) {
            String biome=row.getKey();
            Set<String> animals=row.getValue().species();
            assertTrue(animals.size()>=5,biome+" "+animals);
            for(String id:animals) {
                assertTrue(VanillaHabitats.accepts(id,biome),biome+" "+id);
                assertTrue(id.matches("[a-z_]+"),id);
                seen.add(id);
            }
            pairs+=animals.size();
        }
        System.out.printf("Resident wildlife across %d biomes, %d species, %d biome and species pairs%n",
                BiomeResidents.BIOMES.size(),seen.size(),pairs);
    }

    @Test void specialHabitatsStaySeparate() {
        for(String id:Set.of("cave_woodrat","bat_colony","cave_cricket","ice_worm","frostling"))
            assertTrue(BiomeResidents.includes("ice_caves",id));
        assertFalse(BiomeResidents.includes("ice_caves","oilbird"));
        for(String id:Set.of("hippo","crocodile","brine_shrimp_swarm"))
            assertFalse(BiomeResidents.includes("frozen_river",id));
        for(String id:Set.of("smoldered","embered","quicksilver_lurker"))
            assertFalse(BiomeResidents.includes("deep_dark",id));
        assertFalse(BiomeResidents.includes("brine_pool","minnow"));
        assertFalse(BiomeResidents.includes("crater_lake","brook_trout"));
        assertFalse(BiomeResidents.includes("the_void","cave_cricket"));
    }
}
