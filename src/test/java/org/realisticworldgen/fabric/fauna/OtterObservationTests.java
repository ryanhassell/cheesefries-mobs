package org.realisticworldgen.fabric.fauna;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OtterObservationTests {
    private static final UUID ID=new UUID(42,32);
    private static final Vec3 EAST=new Vec3(1,0,0);
    private static final OtterObservation.Sample START=new OtterObservation.Sample(ID,10,40,Vec3.ZERO,EAST);

    @Test void tracksTheSameSwimmerInTheSameStreamAtSuccessiveLooks() {
        var end=new OtterObservation.Sample(ID,20,50,new Vec3(.75,.1,.1),EAST);
        assertTrue(OtterObservation.withCurrent(START,end));
        assertFalse(OtterObservation.withCurrent(null,end));
        assertFalse(OtterObservation.withCurrent(START,new OtterObservation.Sample(new UUID(42,31),20,50,EAST,EAST)));
        assertFalse(OtterObservation.withCurrent(START,new OtterObservation.Sample(ID,30,60,EAST,EAST)));
        assertFalse(OtterObservation.withCurrent(START,new OtterObservation.Sample(ID,20,41,EAST,EAST)));
        assertFalse(OtterObservation.withCurrent(START,new OtterObservation.Sample(ID,20,50,EAST,EAST.scale(-1))));
        for(var travel:new Vec3[]{Vec3.ZERO,new Vec3(.1,0,0),EAST.scale(-1),EAST.scale(3),
                new Vec3(0,0,1),new Vec3(1,1,0)})
            assertFalse(OtterObservation.withCurrent(START,new OtterObservation.Sample(ID,20,50,travel,EAST)));
    }

    @Test void everyJournalOffsetCanSeeARideInEitherWaterModel() {
        for(double speed:new double[]{0,.0301,.06,.0849}) {
            var track=org.realisticworldgen.fabric.OtterReachTests.track(speed==0,speed);
            for(int i=0;i<10;i++) {
                var a=new OtterObservation.Sample(ID,i,i+100,track.get(i),EAST);
                var b=new OtterObservation.Sample(ID,i+10,i+110,track.get(i+10),EAST);
                assertTrue(OtterObservation.withCurrent(a,b));
                assertFalse(OtterObservation.withCurrent(a,
                        new OtterObservation.Sample(ID,i+10,i+110,track.get(i+10),EAST.scale(-1))));
            }
        }
    }

    @Test void bothMammalAwardsDecodeWithVanillaRegistries() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var ops=RegistryOps.create(JsonOps.INSTANCE,RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        for(var key:new String[]{"beaver_dive","otter_current"}) {
            var file=Path.of("src/main/resources/data/realistic_worldgen/advancement/river_life/"+key+".json");
            var event=Advancement.CODEC.parse(ops,JsonParser.parseString(Files.readString(file))).getOrThrow();
            assertEquals("minecraft:adventure/root",event.parent().orElseThrow().toString());
            assertSame(CriteriaTriggers.IMPOSSIBLE,event.criteria().get("witnessed").trigger());
            var viewer=new AdvancementProgress();
            var bystander=new AdvancementProgress();
            viewer.update(event.requirements());
            bystander.update(event.requirements());
            assertTrue(viewer.grantProgress("witnessed"));
            assertTrue(viewer.isDone());
            assertFalse(viewer.grantProgress("witnessed"));
            assertFalse(bystander.isDone());
        }
    }
}
