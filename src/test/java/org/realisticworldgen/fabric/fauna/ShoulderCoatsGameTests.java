package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;

import java.util.UUID;

public class ShoulderCoatsGameTests {
    @GameTest
    public void perchSyncUsesActualSavedCoatAndKeepsTheNativeVariant(GameTestHelper h) {
        var player = h.makeMockServerPlayerInLevel();
        player.setOnGround(true);
        var bird = EntityTypes.PARROT.create(h.getLevel(), EntitySpawnReason.COMMAND);
        bird.setUUID(new UUID(1L << 32, Long.MIN_VALUE + 1));
        ShinyCharm.preserve(bird);
        var nativeVariant = bird.getVariant();
        h.assertTrue(bird.setEntityOnShoulder(player), "could not perch the first bird");
        h.assertTrue(ShoulderCoats.mask(player) == 1, "left shoulder must be shiny");
        h.assertTrue(player.getShoulderParrotLeft().orElseThrow() == nativeVariant, "native plumage changed");
        // A stored charm promotion must still render even when its UUID alone would lose.
        var promoted = player.getShoulderEntityLeft().copy();
        promoted.store("UUID", UUIDUtil.CODEC, new UUID(1L << 32, Long.MIN_VALUE + 2));
        h.assertTrue(player.setEntityOnShoulder(promoted), "could not restore second bird");
        h.assertTrue(ShoulderCoats.mask(player) == 3, "lost saved coat on the right shoulder");
        h.assertTrue(player.getShoulderParrotRight().orElseThrow() == nativeVariant, "right plumage changed");
        h.succeed();
    }
}
