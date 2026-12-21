package org.realisticworldgen.fabric;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.CanaryAir.*;

class CanaryInspectionTests {
    private final Tracker bird=new Tracker();

    @Test void displaysTheLatestReadingWithoutASecondProbe() {
        int[] probes={0};
        CanaryService.pass(7,()->read(3,4,y->{probes[0]++;return y==3?.01:0;},-100),bird);
        for(int i=0;i<20;i++) assertTrue(CanaryService.report(bird).getString().contains("quiet"));
        assertEquals(PROBES,probes[0]);
        assertEquals(State.SILENT,bird.shown());
        bird.step(new Reading(0,.06,false,false));
        assertTrue(CanaryService.report(bird).getString().contains("drooping"));
        bird.step(new Reading(0,.25,false,false));
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.RED),CanaryService.report(bird).getStyle().getColor());
    }

    @Test void downBirdCountsOnlyConsecutiveCleanSamples() {
        bird.step(new Reading(0,.25,false,false));
        for(int remaining=9;remaining>=1;remaining--) {
            bird.step(Reading.CLEAN);
            assertEquals(State.DOWN,bird.shown());
            assertTrue(CanaryService.report(bird).getString().contains(remaining+" s."));
            assertEquals(RECOVER-remaining*EVERY,bird.clean());
        }
        bird.step(Reading.CLEAN);
        assertTrue(CanaryService.report(bird).getString().contains("singing"));
    }

    @Test void renewedExposureCancelsCountdownWhileSpriteRemainsDown() {
        bird.step(new Reading(0,0,true,true),LIMNIC_DOWN);
        bird.step(Reading.CLEAN,100);
        assertTrue(CanaryService.report(bird).getString().contains("recovering"));
        bird.step(new Reading(0,0,true,false));
        assertEquals(State.DOWN,bird.shown());
        assertEquals(0,bird.clean());
        assertTrue(CanaryService.report(bird).getString().contains("Move to clean air"));
        bird.step(Reading.CLEAN);
        assertTrue(CanaryService.report(bird).getString().contains("9 s."));
    }

    @Test void inspectionNeverAdvancesEitherPlayersClock() {
        var other=new Tracker();
        for(int i=1;i<=5;i++) {
            bird.step(new Reading(0,0,true,true));
            for(int check=0;check<20;check++)CanaryService.report(bird);
            assertEquals(i*EVERY,bird.under());
            assertEquals(i<5?State.DROOPED:State.DOWN,bird.shown());
            assertEquals(State.SINGING,other.shown());
        }
    }
}
