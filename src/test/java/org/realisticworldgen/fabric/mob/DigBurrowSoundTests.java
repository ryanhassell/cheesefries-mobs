package org.realisticworldgen.fabric.mob;

import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvents;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.DigBurrowGoal.Shape;

import static org.junit.jupiter.api.Assertions.*;

class DigBurrowSoundTests {
    @Test void onlyAardvarkCutsUseTheAardvarkDigEvent() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        assertEquals(Identifier.parse("realistic_worldgen:mob.aardvark.scrape"),
                Shape.AARDVARK.cutSound().location());
        var earth = SoundEvents.ROOTED_DIRT.breakSound().orElseThrow().value();
        assertSame(earth, Shape.PANGOLIN.cutSound());
        assertSame(earth, Shape.TORTOISE.cutSound());
    }
}
