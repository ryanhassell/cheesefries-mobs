package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.ints.Int2ByteMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AnimalThrowsTests {
    private static Object field(Object effect,String name) throws ReflectiveOperationException {
        var field=effect.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(effect);
    }

    @Test void entityIdsAreLocalToOneTimeline() throws ReflectiveOperationException {
        var air=new Air.State();
        for(var example:Map.of(new OtterThrows(),"blows",new BearThrows(),"was",new MuskOxThrows(),"last",
                new BeaverThrows(),"watched",new HeronThrows(),"watched",new RiverOtterThrows(),"watched",
                new WhaleThrows(),"watched",new OrcaThrows(),"watched").entrySet()) {
            var effect=example.getKey();
            air.time=100_000;
            effect.want(air);
            var history=(Map<?,?>)field(effect,example.getValue());
            if(history instanceof Int2ByteMap bytes)bytes.put(7,(byte)1);
            else ((Int2ObjectMap<?>)history).put(7,null);
            air.time++;
            effect.want(air);
            assertTrue(history.containsKey(7),effect.name());
            air.time=0;
            assertEquals(0,effect.want(air),effect.name());
            assertTrue(history.isEmpty(),effect.name());
        }
    }

    @Test void disconnectDropsMarineSurveysAndForcesNewSearch() throws ReflectiveOperationException {
        for(var effect:List.of(new WhaleThrows(),new OrcaThrows())) {
            var animals=(List<?>)field(effect,effect instanceof WhaleThrows?"whales":"orcas");
            var watched=(Int2ObjectMap<?>)field(effect,"watched");
            var throwsThisTick=(List<?>)field(effect,"throwing");
            var search=effect.getClass().getDeclaredField("search");
            search.setAccessible(true);
            search.setInt(effect,5);
            watched.put(7,null);
            animals.add(null);
            throwsThisTick.add(null);
            effect.forget();
            assertTrue(animals.isEmpty()&&watched.isEmpty()&&throwsThisTick.isEmpty());
            assertEquals(0,search.getInt(effect));
        }
    }

    @Test void baitballLifetimeIncludesBothEndpointsAndRejectsFutureSightings() {
        assertFalse(BaitballChurn.expired(0,0));
        assertFalse(BaitballChurn.expired(100_030,100_000));
        assertTrue(BaitballChurn.expired(100_031,100_000));
        assertTrue(BaitballChurn.expired(99_999,100_000));
        assertTrue(BaitballChurn.expired(0,100_000));
    }
}
