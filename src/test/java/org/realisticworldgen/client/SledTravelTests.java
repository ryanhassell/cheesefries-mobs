package org.realisticworldgen.client;

import java.util.UUID;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.SledTravel.Track.*;

class SledTravelTests {
    private static final UUID DOG = new UUID(0, 1), DEER = new UUID(0, 2);

    @Test void eitherSeatHasOneBudgetEvenAtFullIceSpeed() {
        for (double speed : new double[]{.24, .42, .48, -.09}) {
            var ride = new SledTravel();
            int last = 0, heard = 0, reduced = 0, beats = 0;
            for (int i = 0; i <= 1200; i++) {
                var p = new Vec3(-17, 72, speed * i);
                boolean due = ride.advance(DOG, i, p);
                assertFalse(ride.advance(DOG, i, p));
                if (!due) continue;
                assertTrue(i - last >= 7);
                last = i;
                assertTrue(ride.wispDue(ParticleStatus.ALL));
                assertFalse(ride.wispDue(ParticleStatus.MINIMAL));
                beats++;
                if (ride.soundDue()) heard++;
                if (ride.wispDue(ParticleStatus.DECREASED)) reduced++;
            }
            assertTrue(beats > 0 && beats <= 171);
            assertEquals(beats / 3, heard);
            assertEquals(beats / 2, reduced);
        }
    }

    @Test void stoppingSwappingJumpingOrMissingTicksDiscardsDistance() {
        for (int mode = 0; mode < 4; mode++) {
            var ride = new SledTravel();
            for (int i = 0; i <= 6; i++) assertFalse(ride.advance(DOG, i, new Vec3(i * .48, 68, 3)));
            assertFalse(ride.advance(mode == 0 ? DEER : DOG, mode == 1 ? 8 : 7,
                    new Vec3(mode == 2 ? 90 : 3.36, mode == 3 ? 69 : 68, 3)));
        }
        var ride = new SledTravel();
        for (int i = 0; i < 100; i++) {
            assertFalse(ride.advance(DOG, i, new Vec3(Math.min(6, i) * .48, 68, 3)));
        }
        for (int i = 100; i < 300; i++) assertFalse(ride.advance(DOG, i, new Vec3(i * .07, 68, 3)));
    }

    @Test void powderComesFromTheCollisionTopAndOnlyASoftAccentIsRequested() {
        for (int i = 1; i <= 8; i++) {
            assertEquals(SNOW, SledTravel.layered((i - 1) / 8., i));
            assertEquals(NONE, SledTravel.layered(i / 8., i));
        }
        assertEquals(.065F, SledTravel.gain(SNOW, .42));
        assertEquals(.045F, SledTravel.gain(ICE, .48));
        assertTrue(SledTravel.gain(SNOW, .1) < .02F);
    }
}
