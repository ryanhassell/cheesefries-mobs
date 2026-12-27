package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.CowVariants;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

import java.util.UUID;

public class ShoulderCoatsGameTests {
    @GameTest
    public void perchSyncUsesActualSavedCoatAndKeepsTheNativeVariant(GameTestHelper h) {
        var player = h.makeMockServerPlayerInLevel();
        player.setOnGround(true);
        var level = h.getLevel();
        var bird = EntityTypes.PARROT.create(level, EntitySpawnReason.COMMAND);
        bird.setUUID(new UUID(1L << 32, Long.MIN_VALUE + 1));
        bird.setComponent(DataComponents.PARROT_VARIANT, Parrot.Variant.GREEN);
        ShinyCharm.onSpawn(level, bird);
        ShinyCharm.preserve(bird);
        h.assertFalse(WildlifeMorphs.hasRoll(bird), "parrots have only native plumage");
        h.assertTrue(ShinyCharm.coat(bird) == 0 && WildlifeMorphs.form("minecraft_parrot", bird).equals("green"),
                "old winning UUID changed the unperched parrot");
        h.assertTrue(bird.setEntityOnShoulder(player), "could not perch the first bird");
        h.assertTrue(ShoulderCoats.mask(player) == 0, "native bird added a left shoulder overlay");
        h.assertTrue(player.getShoulderParrotLeft().orElseThrow() == Parrot.Variant.GREEN, "left plumage changed");

        // Restore a distinct bird with the obsolete stored promotion, then perch it on the right.
        var tag = player.getShoulderEntityLeft().copy();
        tag.store("UUID", UUIDUtil.CODEC, new UUID(1L << 32, Long.MIN_VALUE + 2));
        var data = tag.getCompoundOrEmpty(AttachmentTarget.NBT_ATTACHMENT_KEY);
        data.putByte(ShinyCharm.COAT_KEY, (byte) 3);
        tag.put(AttachmentTarget.NBT_ATTACHMENT_KEY, data);
        var restored = EntityTypes.PARROT.create(level, EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        h.assertTrue(restored.getVariant() == Parrot.Variant.GREEN, "native variant lost on load");
        h.assertTrue(ShinyCharm.coat(restored) == 0 && WildlifeMorphs.skinPalette(restored) == null,
                "old promotion painted a reloaded bird");
        h.assertTrue(restored.setEntityOnShoulder(player), "could not restore second bird");
        h.assertTrue(player.getShoulderEntityRight().getCompoundOrEmpty(AttachmentTarget.NBT_ATTACHMENT_KEY)
                .getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == 3, "legacy byte did not reach the shoulder");
        ShoulderCoats.refresh(player);
        h.assertTrue(ShoulderCoats.mask(player) == 0, "legacy value reactivated on shoulder refresh");
        h.assertTrue(player.getShoulderParrotRight().orElseThrow() == Parrot.Variant.GREEN, "right plumage changed");
        h.succeed();
    }

    @GameTest
    public void freshFieldRollsOnlyApplyToEligibleNativeHosts(GameTestHelper h) {
        var level = h.getLevel();
        var cows = level.registryAccess().lookupOrThrow(Registries.COW_VARIANT);
        // No charm-dependent candidates. The last identity wins rarity over a common first slot.
        int[] low = {1004, 1020, 1005, 26000};
        String[] cattle = {"temperate", "real_a", "real_b", "shiny"};
        String[] foxes = {"red", "real_a", "red", "shiny"};
        for (int i = 0; i < low.length; i++) {
            var id = new UUID(0x4000L, Long.MIN_VALUE | low[i]);
            var cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
            cow.setComponent(DataComponents.COW_VARIANT, cows.getOrThrow(CowVariants.TEMPERATE));
            cow.setUUID(id);
            var fox = EntityTypes.FOX.create(level, EntitySpawnReason.COMMAND);
            fox.setComponent(DataComponents.FOX_VARIANT, Fox.Variant.RED);
            fox.setUUID(id);
            h.assertTrue(WildlifeMorphs.form("minecraft_cow", cow).equals("temperate")
                    && WildlifeMorphs.form("minecraft_fox", fox).equals("red"), "UUID alone activated an extra");
            ShinyCharm.onSpawn(level, cow);
            ShinyCharm.onSpawn(level, fox);
            h.assertTrue(WildlifeMorphs.form("minecraft_cow", cow).equals(cattle[i]), "cow draw " + low[i]);
            h.assertTrue(WildlifeMorphs.form("minecraft_fox", fox).equals(foxes[i]), "fox draw " + low[i]);
            h.assertTrue(cow.get(DataComponents.COW_VARIANT).is(CowVariants.TEMPERATE)
                    && fox.getVariant() == Fox.Variant.RED, "native variant overwritten");
            var saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            cow.saveWithoutId(saved);
            byte encoded = saved.buildResult().getCompoundOrEmpty(AttachmentTarget.NBT_ATTACHMENT_KEY)
                    .getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            h.assertTrue(encoded == 4 + i, "expected deliberate field byte " + (4 + i) + ", got " + encoded);

            cow.setComponent(DataComponents.COW_VARIANT, cows.getOrThrow(CowVariants.WARM));
            fox.setComponent(DataComponents.FOX_VARIANT, Fox.Variant.SNOW);
            h.assertTrue(WildlifeMorphs.form("minecraft_cow", cow).equals("warm")
                    && WildlifeMorphs.form("minecraft_fox", fox).equals("snow"), "wrong host accepted");
            h.assertTrue(WildlifeMorphs.skinPalette(cow) == null && WildlifeMorphs.skinPalette(fox) == null,
                    "ineligible hosts retained custom paint");
        }
        h.succeed();
    }
}
