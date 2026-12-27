package org.realisticworldgen.fabric.fauna;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WildlifeSightings.Locations;
import org.realisticworldgen.fabric.fauna.WildlifeSightings.Place;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class WildlifeSightingsTests {
    @Test void firstPositionSurvivesReloadAndNeverFollowsTheAnimal() {
        var first=new Place(Identifier.parse("minecraft:overworld"),-115,912);
        var later=new Place(Identifier.parse("minecraft:the_nether"),30,80);
        var observed=Locations.EMPTY.first("beaver.base",first);
        assertSame(observed,observed.first("beaver.base",later));
        var both=observed.first("beaver.shiny",later);
        var data=Locations.CODEC.encodeStart(JsonOps.INSTANCE,both).getOrThrow();
        var restored=Locations.CODEC.parse(JsonOps.INSTANCE,data).getOrThrow();
        assertEquals(both,restored);
        assertEquals(first,restored.positions().get("beaver.base"));
        assertEquals(later,restored.positions().get("beaver.shiny"));
        assertFalse(observed.positions().containsKey("beaver.shiny"));
        assertTrue(Locations.EMPTY.positions().isEmpty());
    }

    @Test void preAtlasAwardsHaveNoInventedLocationAndRevokedCriteriaHideTheirPin() {
        String key="beaver.base";
        var old=Locations.EMPTY.row(key,true);
        assertTrue(old.seen());
        assertEquals("",old.dimension());
        var places=Locations.EMPTY.first(key,new Place(Identifier.parse("minecraft:overworld"),0,0));
        assertEquals("minecraft:overworld",places.row(key,true).dimension());
        assertEquals(Locations.EMPTY.row(key,false),places.row(key,false));
    }

    @Test void everyShippedCriterionFitsThePrivatePacket() throws Exception {
        assertEquals(Identifier.parse("realistic_worldgen:wildlife_pages_v2"),WildlifePages.TYPE.id());
        var seen=new HashSet<String>();
        var rows=new ArrayList<WildlifePages.Row>();
        for(String name:List.of("field_guide_v2","rare_sightings_v2")) {
            String path="/data/realistic_worldgen/advancement/wildlife/"+name+".json";
            try(var in=new InputStreamReader(getClass().getResourceAsStream(path),StandardCharsets.UTF_8)) {
                var criteria=JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("criteria");
                for(String criterion:criteria.keySet()) {
                    String key=criterion+(name.equals("field_guide_v2")?"":".shiny");
                    assertTrue(seen.add(key),key);
                    rows.add(Locations.EMPTY.row(key,false));
                }
            }
        }
        assertTrue(seen.contains("beaver.base"));
        var expected=new HashSet<String>();
        WildlifeMorphs.forms().forEach((animal,forms)->forms.forEach(form->expected.add(animal+"."+form)));
        assertEquals(expected,seen,"no orphan or missing criteria");
        assertTrue(seen.size()<=WildlifePages.LIMIT);
        assertTrue(seen.containsAll(List.of("minecraft_wolf.pale","minecraft_cat.jellie",
                "minecraft_sheep.white","freshwater_mussel.swan","minecraft_cow.warm",
                "minecraft_cow.real_a","minecraft_cow.real_b","minecraft_fox.red","minecraft_fox.real_a",
                "minecraft_fox.shiny","beaver.shiny","plains_zebra.shiny","river_otter.shiny")));
        for(String retired:List.of("minecraft_sheep.shiny","minecraft_fox.real_b","minecraft_bee.warm",
                "minecraft_copper_golem.shiny","minecraft_skeleton_horse.shiny","minecraft_parrot.shiny"))
            assertFalse(seen.contains(retired),retired);
        assertTrue(seen.stream().noneMatch(key->key.startsWith("minecraft_zombie")));
        assertFalse(seen.contains("quicksilver_lurker.shiny"));
        var surveyed=rows.stream().map(row->new WildlifePages.Row(row.key(),true,
                "minecraft:overworld",-21234,8192)).toList();
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            for(var packet:List.of(new WildlifePages(true,rows),new WildlifePages(true,surveyed),new WildlifePages(false,List.of(
                    new WildlifePages.Row("beaver.shiny",true,"minecraft:overworld",-9000,2700))))) {
                WildlifePages.CODEC.encode(buf,packet);
                assertTrue(buf.readableBytes()<1024*1024);
                assertEquals(packet,WildlifePages.CODEC.decode(buf));
                assertEquals(0,buf.readableBytes());
            }
        } finally {buf.release();}
    }

    @Test void firstLocationsStayIndependentAcrossNativeFieldAndRareRows() {
        var nativePin=new Place(Identifier.parse("minecraft:overworld"),-7,19);
        var fieldPin=new Place(Identifier.parse("minecraft:the_end"),0,0);
        var rarePin=new Place(Identifier.parse("minecraft:the_nether"),134,-85);
        String nativeKey="minecraft_fox.red", fieldKey="minecraft_fox.real_a", rareKey="minecraft_fox.shiny";
        var pins=Locations.EMPTY.first(WildlifeMigration.locationKey(nativeKey),nativePin)
                .first(WildlifeMigration.locationKey(fieldKey),fieldPin)
                .first(WildlifeMigration.locationKey(rareKey),rarePin);
        var encoded=Locations.CODEC.encodeStart(JsonOps.INSTANCE,pins).getOrThrow();
        var saved=Locations.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow();
        assertEquals(new WildlifePages.Row(nativeKey,true,"minecraft:overworld",-7,19),saved.row(nativeKey,true));
        assertEquals(new WildlifePages.Row(fieldKey,true,"minecraft:the_end",0,0),saved.row(fieldKey,true));
        assertEquals(new WildlifePages.Row(rareKey,true,"minecraft:the_nether",134,-85),saved.row(rareKey,true));
        for(String key:List.of(nativeKey,fieldKey,rareKey))
            assertEquals(new WildlifePages.Row(key,false,"",0,0),saved.row(key,false));
        assertEquals(new WildlifePages.Row("minecraft_fox.snow",true,"",0,0),saved.row("minecraft_fox.snow",true));
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            var delta=new WildlifePages(false,List.of(saved.row(fieldKey,true)));
            WildlifePages.CODEC.encode(buf,delta);
            assertEquals(delta,WildlifePages.CODEC.decode(buf));
            assertEquals(0,buf.readableBytes());
        } finally {buf.release();}
    }

    @Test void badRowsAndOversizedPagesAreRejected() {
        assertThrows(IllegalArgumentException.class,()->new WildlifePages.Row("v2:minecraft_fox.shiny",true,"",0,0));
        assertThrows(IllegalArgumentException.class,()->new WildlifePages.Row("minecraft_fox.red",true,"",12,4));
        assertThrows(IllegalArgumentException.class,()->new WildlifePages.Row("beaver",true,"",0,0));
        assertThrows(IllegalArgumentException.class,()->new WildlifePages.Row("beaver.base",false,"minecraft:overworld",1,2));
        assertThrows(IllegalArgumentException.class,()->new WildlifePages(false,List.of()));
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeBoolean(true);
            buf.writeVarInt(WildlifePages.LIMIT+1);
            assertThrows(IllegalArgumentException.class,()->WildlifePages.CODEC.decode(buf));
        } finally {buf.release();}
    }
}
