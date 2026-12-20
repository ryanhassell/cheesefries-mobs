package org.realisticworldgen.client;

import com.google.gson.JsonParser;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import java.io.BufferedInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.BigFaunaCall.*;

class BigFaunaVoiceTests {
    private static final Path ASSETS=Path.of("src/main/resources/assets/realistic_worldgen");

    @Test void everyCallHasItsOwnFileAndEnglishSubtitle() throws Exception {
        var sounds=JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"))).getAsJsonObject();
        var text=JsonParser.parseString(Files.readString(ASSETS.resolve("lang/en_us.json"))).getAsJsonObject();
        var hashes=new HashSet<String>();
        for(var call:BigFaunaCall.values()) {
            var entry=sounds.getAsJsonObject(call.key);
            assertNotNull(entry,call.key);
            String sub="subtitles.realistic_worldgen."+call.key;
            assertEquals(sub,entry.get("subtitle").getAsString());
            assertTrue(text.has(sub)&&!text.get(sub).getAsString().isBlank(),sub);
            String stem="ambient/"+call.key.replace('.','_');
            var files=entry.getAsJsonArray("sounds");
            assertTrue(files.size()==1||files.size()==3,call.key);
            for(int i=0;i<files.size();i++) {
                String path=stem+(i==0?"":"_"+(i+1));
                assertEquals("realistic_worldgen:"+path,files.get(i).getAsJsonObject().get("name").getAsString());
                Path ogg=ASSETS.resolve("sounds/"+path+".ogg");
                byte[] digest=MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(ogg));
                assertTrue(hashes.add(HexFormat.of().formatHex(digest)),call.key);
            }
        }
        assertEquals(188 + 57*3,hashes.size());
    }

    @Test void minecraftDecodesAllCallsWithinTheQuietBand() throws Exception {
        var sounds=JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"))).getAsJsonObject();
        for(var call:BigFaunaCall.values()) {
            for(var sample:sounds.getAsJsonObject(call.key).getAsJsonArray("sounds")) {
                var path=sample.getAsJsonObject().get("name").getAsString().split(":")[1];
                var ogg=ASSETS.resolve("sounds/"+path+".ogg");
                try(var stream=new JOrbisAudioStream(new BufferedInputStream(Files.newInputStream(ogg)))) {
                    assertEquals(1,stream.getFormat().getChannels());
                    assertEquals(32000F,stream.getFormat().getSampleRate());
                    var meter=new Meter();
                    while(stream.readChunk(meter::sample))assertTrue(meter.count<=32000*4,call.key);
                    double rms=10*Math.log10(meter.energy/meter.count),peak=20*Math.log10(meter.peak);
                    System.out.printf(Locale.ROOT,"VOICE,%s,%.3f,%.3f,%.3f%n",call.key,meter.count/32000.,rms,peak);
                    assertTrue(rms>=-32&&rms<=-22,call.key+" RMS "+rms);
                    assertTrue(peak>=-15&&peak<=-9,call.key+" peak "+peak);
                }
            }
        }
    }

    private static final class Meter {
        int count;
        double energy,peak;
        void sample(float v) {count++;energy+=v*v;peak=Math.max(peak,Math.abs(v));}
    }

    @Test void calvesHaveTheirOwnVoiceAndBullCallsFollowLocalAutumn() {
        for(int month=0;month<12;month++) {
            assertEquals(MOOSE_CALF_BLEAT,BigFaunaIdle.moose(true,true,false,month));
            assertEquals(MOOSE_CALF_BLEAT,BigFaunaIdle.moose(true,false,true,month));
            assertEquals(MOOSE_MOAN,BigFaunaIdle.moose(false,false,true,month));
            assertNull(BigFaunaIdle.moose(false,false,false,month));
            assertEquals(month>=8&&month<=10?MOOSE_CROAK:null,BigFaunaIdle.moose(false,true,true,month));
        }
    }
}
