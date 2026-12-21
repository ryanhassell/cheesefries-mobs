package org.realisticworldgen.client;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.SnowshoeHare.State;

import static org.junit.jupiter.api.Assertions.*;

class HareObserverTests {
    @BeforeAll static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    @Test void newObserverDoesNotReplayAnOngoingBiteFromIdle() {
        var first=new SnowshoeHareRenderer.Ease();
        first.update(State.IDLE,0);
        first.update(State.BROWSE,1);
        assertEquals(0,first.mix);
        first.update(State.BROWSE,5);
        assertEquals(.5F,first.mix);
        first.update(State.BROWSE,11);
        var late=new SnowshoeHareRenderer.Ease();
        late.update(State.BROWSE,0);
        assertEquals(State.BROWSE,late.from);
        assertEquals(first.state,late.state);
        assertEquals(1,late.mix);
        assertEquals(first.mix,late.mix);
    }
    @Test void aSecondExtractionAtTheSameTimeCanAlreadySeeAnAlarm() {
        var observer=new SnowshoeHareRenderer.Ease();
        observer.update(State.BROWSE,8);
        observer.update(State.WATCH,8);
        assertEquals(State.BROWSE,observer.from);
        assertEquals(State.WATCH,observer.state);
        assertEquals(0,observer.mix);
        observer.update(State.WATCH,16);
        assertEquals(1,observer.mix);
    }
}
