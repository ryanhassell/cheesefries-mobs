package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.phys.Vec3;

public class BirthHabitatGameTests {
    @GameTest
    public void grovesFavorTheSamePatchesForLife(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(2, 112, 2));
        var at = new BlockPos((origin.getX() & ~15) + 8, origin.getY(), (origin.getZ() & ~15) + 8);
        var position = Vec3.atBottomCenterOf(at);
        var a = at.above(4);
        var b = a.east(2);
        var oldA = level.getBlockState(a);
        var oldB = level.getBlockState(b);
        var dog = WildDogContent.TYPE.create(level, EntitySpawnReason.NATURAL);
        dog.setUUID(new UUID(10101, 10101 ^ 6));
        dog.snapTo(position, 0, 0);
        try {
            var chunk = level.getChunkAt(at);
            h.assertFalse(BirthHabitat.canopy(chunk, at), "the raised control starts open");
            level.setBlock(a, Blocks.ACACIA_LEAVES.defaultBlockState(), 2);
            h.assertFalse(BirthHabitat.canopy(chunk, at), "one leaf column is not a grove");
            level.setBlock(b, Blocks.ACACIA_LEAVES.defaultBlockState(), 2);
            h.assertTrue(BirthHabitat.canopy(chunk, at), "acacia canopy recognized");
            h.assertTrue(BirthHabitat.sample(dog, level, null) == BirthHabitat.Bias.WOODLAND,
                    "a grove can influence a dog even outside a forest biome");
            var legacy = FormLifecycleGameTests.reload(h, dog);
            ShinyCharm.onSpawn(level, legacy);
            h.assertTrue(WildlifeMorphs.form("african_wild_dog", legacy).equals("base"), "old unmarked dog stays native");
            h.assertTrue(level.addFreshEntity(dog), "natural addition");
            h.assertTrue(WildlifeMorphs.form("african_wild_dog", dog).equals("pale"), "white-spotted flank slot");
            level.setBlock(a, oldA, 2);
            level.setBlock(b, oldB, 2);
            h.assertFalse(BirthHabitat.canopy(chunk, at), "canopy cleared");
            dog.snapTo(position.add(0, -15, 0), 0, 0);
            ShinyCharm.onSpawn(level, dog);
            var loaded = FormLifecycleGameTests.reload(h, dog);
            h.assertTrue(WildlifeMorphs.form("african_wild_dog", loaded).equals("pale"),
                    "position, lost cover and save/load never reroll the dog");
        } finally {
            dog.discard();
            level.setBlock(a, oldA, 2);
            level.setBlock(b, oldB, 2);
        }
        h.succeed();
    }

    @GameTest
    public void firstBasaltBirthSticksAndOldUnmarkedPikaStaysNative(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(2, 112, 2));
        var before = level.getBlockState(at.below());
        var pika = PikaContent.TYPE.create(level, EntitySpawnReason.BREEDING);
        pika.setUUID(new UUID(10317, 10317 ^ 6));
        pika.snapTo(Vec3.atBottomCenterOf(at), 0, 0);
        try {
            var flow = org.realisticworldgen.fabric.VolcanoContent.PAHOEHOE_BASALT.defaultBlockState();
            h.assertTrue(BirthHabitat.pika(flow) == BirthHabitat.Bias.LAVA_FIELD, "registered pahoehoe basalt");
            level.setBlock(at.below(), Blocks.BASALT.defaultBlockState(), 2);
            var legacy = FormLifecycleGameTests.reload(h, pika);
            ShinyCharm.onSpawn(level, legacy);
            h.assertTrue(WildlifeMorphs.form("american_pika", legacy).equals("base"), "untagged save stays native");
            h.assertTrue(level.addFreshEntity(pika), "fresh pika inserted");
            h.assertTrue(WildlifeMorphs.form("american_pika", pika).equals("warm") && !pika.black(), "lava-field coat");
            level.setBlock(at.below(), Blocks.STONE.defaultBlockState(), 2);
            h.assertTrue(BirthHabitat.sample(pika, level, null) == BirthHabitat.Bias.NONE, "stone is neutral");
            var loaded = FormLifecycleGameTests.reload(h, pika);
            ShinyCharm.onSpawn(level, loaded);
            h.assertTrue(WildlifeMorphs.form("american_pika", loaded).equals("warm"), "saved decision survives a move");
        } finally {
            pika.discard();
            level.setBlock(at.below(), before, 2);
        }
        h.succeed();
    }

    @GameTest
    public void generatedBighornUsesTheSuppliedBirthChunk(GameTestHelper h) {
        var level = h.getLevel();
        var sheep = BighornContent.TYPE.create(level, EntitySpawnReason.NATURAL);
        sheep.setUUID(new UUID(10318, 10318 ^ 6));
        sheep.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 2))), 0, 0);
        var biomes = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var desert = new EmptyLevelChunk(level, sheep.chunkPosition(), biomes.getOrThrow(Biomes.BADLANDS));
        var peak = new EmptyLevelChunk(level, sheep.chunkPosition(), biomes.getOrThrow(Biomes.STONY_PEAKS));
        h.assertTrue(!sheep.restoredLocalCoat() && !WildlifeMorphs.eligible(sheep), "ordinary birth only");
        h.assertTrue(ShinyCharm.localChoice(sheep, null, desert) == 1, "desert slate");
        h.assertTrue(ShinyCharm.localChoice(sheep, null, peak) == 0, "ordinary peak");
        var loaded = (Bighorn) FormLifecycleGameTests.reload(h, sheep);
        h.assertTrue(loaded.restoredLocalCoat(), "a loaded sheep is never a fresh birth");
        h.succeed();
    }

    @GameTest
    public void redAndGraySubstratesFavorDifferentLocalForms(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(2, 112, 2));
        var before = level.getBlockState(at.below());
        try {
            var red = HornedLizardContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            var gray = HornedLizardContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            red.setUUID(new UUID(10317, 10317 ^ 6));
            gray.setUUID(new UUID(10318, 10318 ^ 6));
            for (var lizard : java.util.List.of(red, gray)) {
                lizard.snapTo(Vec3.atBottomCenterOf(at), 0, 0);
                h.assertTrue(ExtraCoats.ordinary(lizard.getUUID()) == 0, "base control");
            }
            level.setBlock(at.below(), Blocks.RED_SAND.defaultBlockState(), 2);
            ShinyCharm.onSpawn(level, red);
            level.setBlock(at.below(), Blocks.GRAVEL.defaultBlockState(), 2);
            ShinyCharm.onSpawn(level, gray);
            ShinyCharm.onSpawn(level, red);
            h.assertTrue(WildlifeMorphs.form("texas_horned_lizard", red).equals("warm"), "red soil kept after move");
            h.assertTrue(WildlifeMorphs.form("texas_horned_lizard", gray).equals("pale"), "gray soil");
            h.assertTrue(BirthHabitat.soil(Blocks.SAND.defaultBlockState()) == BirthHabitat.Bias.NONE, "tan sand neutral");
        } finally {
            level.setBlock(at.below(), before, 2);
        }
        h.succeed();
    }
}
