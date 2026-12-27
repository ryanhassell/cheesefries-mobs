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
        h.assertFalse(WildlifeMorphs.canRoll(bird), "green parrot accepted a red-blue field mark");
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
    public void greenTipsSurvivePerchingWithoutRecastingAnOldBird(GameTestHelper h) {
        String species = "minecraft_parrot";
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setOnGround(true);
        var bird = EntityTypes.PARROT.create(level, EntitySpawnReason.NATURAL);
        bird.snapTo(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2))));
        bird.setComponent(DataComponents.PARROT_VARIANT, Parrot.Variant.RED_BLUE);
        bird.setUUID(new UUID(0x504152524f544120L, Long.MIN_VALUE | 9));
        h.assertTrue(!bird.isBaby() && WildlifeJournal.form(species, bird).equals("red_blue"),
                "UUID alone revealed a marking");
        h.assertTrue(level.addFreshEntity(bird), "fresh bird not admitted");
        h.assertTrue(!WildlifeMorphs.eligible(bird) && WildlifeJournal.form(species, bird).equals("real_a")
                && WildlifeMorphs.skinPalette(bird) != null
                && WildlifeMorphs.skinPalette(bird).design().equals("minecraft_parrot.real_a"), "fresh appearance");
        bird.tame(player);
        h.assertTrue(bird.setEntityOnShoulder(player), "tamed bird could not perch");
        var tag = player.getShoulderEntityLeft().copy();
        h.assertTrue(ShoulderCoats.mask(player) == 1
                && player.getShoulderParrotLeft().orElseThrow() == Parrot.Variant.RED_BLUE, "left host or mark");

        // A stored winner must survive even with a replacement UUID that would miss.
        var miss = new UUID(0x504152524f544120L, Long.MIN_VALUE | 4);
        h.assertTrue(ShinyCharm.fieldOrdinary(species, miss) == 0, "control must miss a fresh draw");
        tag.store("UUID", UUIDUtil.CODEC, miss);
        var released = EntityTypes.PARROT.create(level, EntitySpawnReason.LOAD);
        released.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        h.assertTrue(level.addWithUUID(released), "release failed");
        h.assertTrue(released.isTame() && ShinyCharm.coat(released) == 1
                && WildlifeJournal.form(species, released).equals("real_a"), "stored marking lost");
        released.setComponent(DataComponents.PARROT_VARIANT, Parrot.Variant.GREEN);
        h.assertTrue(WildlifeMorphs.skinPalette(released) == null && WildlifeJournal.form(species, released).equals("green"),
                "foreign host revealed a saved mark");
        released.discard();

        // Vanilla releases old shoulder residents via addWithUUID, even if their UUID was absent.
        tag.remove(AttachmentTarget.NBT_ATTACHMENT_KEY);
        tag.remove("UUID");
        var old = EntityTypes.PARROT.create(level, EntitySpawnReason.LOAD);
        old.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        old.setUUID(new UUID(0x504152524f544120L, Long.MIN_VALUE | 20));
        h.assertTrue(ShinyCharm.fieldOrdinary(species, old.getUUID()) == 1, "control must win a fresh draw");
        h.assertTrue(level.addWithUUID(old), "legacy release failed");
        ShinyCharm.onSpawn(level, old); // Even an extra admission callback must respect the preserved miss.
        h.assertTrue(WildlifeJournal.form(species, old).equals("red_blue") && old.setEntityOnShoulder(player),
                "legacy resident changed");
        h.assertTrue(ShoulderCoats.mask(player) == 1 && player.getShoulderParrotRight().orElseThrow() == Parrot.Variant.RED_BLUE
                && player.getShoulderEntityRight().getCompoundOrEmpty(AttachmentTarget.NBT_ATTACHMENT_KEY)
                .getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == 4, "old resident did not keep its native result");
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
