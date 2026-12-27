package org.realisticworldgen.client;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundEventRegistration;
import net.minecraft.client.resources.sounds.SoundEventRegistrationSerializer;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import static org.junit.jupiter.api.Assertions.*;

class OilbirdClickTests {
    // Worldgen shares this namespace. Read the entry that actually supplies the call.
    private static Sound sound(String key) throws Exception {
        var files=OilbirdClickTests.class.getClassLoader().getResources("assets/realistic_worldgen/sounds.json");
        for(var file:Collections.list(files)) {
            try(var reader=new InputStreamReader(file.openStream(),StandardCharsets.UTF_8)) {
                var entry=JsonParser.parseReader(reader).getAsJsonObject().get(key);
                if(entry==null)continue;
                var registered=new SoundEventRegistrationSerializer().deserialize(entry,SoundEventRegistration.class,null);
                assertEquals(1,registered.getSounds().size());
                return registered.getSounds().getFirst();
            }
        }
        throw new AssertionError("Missing sound "+key);
    }

    @Test void theQuietClickReachesTheOuterListenerButTheAlarmStaysLocal() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        float radius=BigFaunaCall.OILBIRD_CLICK.event().getRange(.24F);
        assertEquals(32F,radius);
        assertEquals(radius,sound("mob.oilbird.click").getAttenuationDistance(.24F));
        assertEquals(16F,sound("mob.oilbird.alarm").getAttenuationDistance(.22F));
    }
}
