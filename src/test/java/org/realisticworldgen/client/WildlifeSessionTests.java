package org.realisticworldgen.client;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WildlifePages;

import static org.junit.jupiter.api.Assertions.*;

class WildlifeSessionTests {
    private record Endpoint(String server) {}
    private static WildlifePages sighting(boolean snapshot,int x) {
        return new WildlifePages(snapshot,List.of(
                new WildlifePages.Row("beaver.base",true,"minecraft:overworld",x,11)));
    }

    @Test void aNewPlayListenerCannotInheritAnotherPlayersIndexOrLoseItsOwn() {
        var refreshes=new AtomicInteger();
        var book=new WildlifeDiscoveries.Session<Endpoint,Endpoint>(refreshes::incrementAndGet);
        // Equal endpoints and identical dimensions do not make these the same play session.
        var a=new Endpoint("same");
        var b=new Endpoint("same");
        var senderA=new Endpoint("same");
        var senderB=new Endpoint("same");
        book.begin(a);
        book.join(a,senderA);
        book.receive(senderA,sighting(true,-101));
        assertEquals(-101,book.entries().getFirst().x());

        book.begin(b); // play -> configuration -> play, no disconnect
        assertTrue(book.entries().isEmpty());
        assertEquals(2,refreshes.get(),"drop the old Atlas pins immediately");
        book.receive(senderA,sighting(true,-301));
        book.join(b,senderB);
        book.receive(senderB,sighting(false,65));
        assertTrue(book.entries().isEmpty(),"a delta must not use the previous roster");
        book.receive(senderB,sighting(true,202));
        var accepted=book.entries();
        int published=refreshes.get();
        book.end(a);
        book.join(a,senderA);
        book.receive(senderA,sighting(false,99));
        book.receive(senderA,sighting(true,-301));
        assertSame(accepted,book.entries());
        assertEquals(published,refreshes.get());
        assertEquals(202,book.entries().getFirst().x());
        book.receive(senderB,sighting(false,207));
        assertEquals(207,book.entries().getFirst().x());
    }

    @Test void missingDisconnectTaskClearsPinsAndInvalidatesTheSenderOnTheNextDetachedTick() {
        var refreshes=new AtomicInteger();
        var book=new WildlifeDiscoveries.Session<Object,Object>(refreshes::incrementAndGet);
        var handler=new Object();
        var sender=new Object();
        book.begin(handler);
        book.detached(); // between INIT and JOIN, no player or level yet
        book.join(handler,sender);
        book.receive(sender,sighting(true,22));
        assertEquals(22,book.entries().getFirst().x());
        book.detached(); // close discarded the queued callback
        book.detached();
        book.join(handler,sender);
        book.receive(sender,sighting(true,23));
        assertTrue(book.entries().isEmpty());
        assertEquals(2,refreshes.get(),"remove the pins once");
        var next=new Object();
        var second=new Object();
        book.begin(next);
        book.join(next,second);
        book.receive(second,sighting(true,24));
        book.end(handler);
        assertEquals(24,book.entries().getFirst().x());
    }

    @Test void quittingBeforeTheRosterArrivesRejectsALateSnapshot() {
        var book=new WildlifeDiscoveries.Session<Object,Object>(()->fail("published stale data"));
        var handler=new Object();
        var sender=new Object();
        book.begin(handler);
        book.join(handler,sender);
        book.detached();
        book.receive(sender,sighting(true,25));
        assertTrue(book.entries().isEmpty());
    }

    @Test void closingTheOwnerInvalidatesBothQueuedUpdatesAndARepeatedJoin() {
        var refreshes=new AtomicInteger();
        var book=new WildlifeDiscoveries.Session<Object,Object>(refreshes::incrementAndGet);
        var handler=new Object();
        var sender=new Object();
        book.begin(handler);
        book.join(handler,sender);
        book.receive(sender,sighting(true,17));
        book.end(handler);
        book.end(handler);
        book.join(handler,sender);
        book.receive(sender,sighting(true,-44));
        assertTrue(book.entries().isEmpty());
        assertEquals(2,refreshes.get());
    }
}
