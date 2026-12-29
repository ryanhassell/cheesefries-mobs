package org.realisticworldgen.fabric.sled;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.HerdContent;
import org.realisticworldgen.fabric.PowderSnowLayerBlock;
import org.realisticworldgen.fabric.SnowloggedVegetationBlock;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

public class SledTeamGameTests {
    @GameTest
    public void bothDogLeadsReturnAndUntieExactlyOnce(GameTestHelper h) {
        try (var yard = new Yard(h)) {
            var driver = yard.player(-1.5);
            var sled = yard.spawn(SledContent.DOG_SLED, 0, 0);
            var left = yard.wolf(driver, -.7, 1.8);
            var right = yard.wolf(driver, .7, 1.8);
            yard.lead(driver, left);
            yard.lead(driver, right);
            yard.click(driver, sled, false);
            yard.heldBy(sled, left, right);
            yard.click(driver, sled, true);
            yard.heldBy(driver, left, right);

            // Exercise vanilla Survival untie too. The two original items are the entire budget.
            driver.interactOn(left, MAIN_HAND, Vec3.ZERO);
            driver.interactOn(right, MAIN_HAND, Vec3.ZERO);
            h.assertTrue(!left.mayBeLeashed() && !right.mayBeLeashed(), "both returned leads untied");
            yard.looseLeads(2);
        }
        h.succeed();
    }

    @GameTest
    public void onlyStandingAdultsOwnedAndLedByDriverJoinDogTeam(GameTestHelper h) {
        try (var yard = new Yard(h)) {
            var driver = yard.player(-1.5);
            var guest = yard.player(1.5);
            var sled = yard.spawn(SledContent.DOG_SLED, 0, 0);
            var sitting = yard.wolf(driver, -1.5, 1.2);
            sitting.setOrderedToSit(true);
            sitting.setInSittingPose(true);
            var pup = yard.wolf(driver, -1.5, -1.2);
            pup.setAge(-1200);
            var foreign = yard.wolf(guest, -.5, -1.8);
            var wrongKind = yard.spawn(HerdContent.REINDEER, -2.5, 0);
            var ready = yard.wolf(driver, .5, 1.8);
            for (Mob animal : List.of(sitting, pup, foreign, wrongKind, ready)) yard.lead(driver, animal);
            yard.click(driver, sled, false);
            yard.heldBy(sled, ready);
            yard.heldBy(driver, sitting, pup, foreign, wrongKind);
            h.assertTrue(sitting.isOrderedToSit() && sitting.isInSittingPose() && pup.isBaby()
                    && foreign.getOwnerReference() != null && foreign.getOwnerReference().matches(guest),
                    "no forced standing, aging or owner transfer");
            yard.click(guest, sled, true);
            yard.heldBy(sled, ready);
            yard.click(driver, sled, true);
            yard.heldBy(driver, ready, sitting, pup, foreign, wrongKind);
        }
        h.succeed();
    }

    @GameTest
    public void adjacentSleighsKeepSeparateDriversCalvesAndLeads(GameTestHelper h) {
        try (var yard = new Yard(h)) {
            var a = yard.player(-1.5);
            var b = yard.player(1.5);
            var first = yard.spawn(SledContent.REINDEER_SLEIGH, 0, 1.2);
            var second = yard.spawn(SledContent.REINDEER_SLEIGH, 0, -1.2);
            var doe = yard.spawn(HerdContent.REINDEER, -1.6, 1.8);
            var calf = yard.spawn(HerdContent.REINDEER, -1.6, -1.2);
            calf.setAge(-1200);
            var buck = yard.spawn(HerdContent.REINDEER, 1.6, -1.8);
            yard.lead(a, calf);
            yard.lead(a, doe);
            yard.lead(b, buck);
            yard.click(a, first, false);
            yard.heldBy(first, doe);
            yard.heldBy(a, calf);
            yard.heldBy(b, buck);
            yard.click(b, first, false);
            h.assertFalse(b.isPassenger(), "guest cannot take the driver's seat of a claimed team");
            yard.heldBy(b, buck);
            yard.click(b, second, false);
            yard.heldBy(second, buck);
            yard.click(b, first, true);
            yard.heldBy(first, doe);
            yard.click(a, first, true);
            yard.heldBy(a, doe, calf);
            yard.heldBy(second, buck);
            yard.click(b, second, true);
            yard.heldBy(b, buck);
        }
        h.succeed();
    }

    @GameTest
    public void savedWolfWaitsForItsSledBeforeDriverRecovery(GameTestHelper h) {
        roundTrip(h, true);
    }

    @GameTest
    public void savedSleighWaitsForItsReindeerBeforeDriverRecovery(GameTestHelper h) {
        roundTrip(h, false);
    }

    @GameTest
    public void whiteNoseSurvivesHitchSaveAndRelease(GameTestHelper h) {
        try (var yard = new Yard(h)) {
            var driver = yard.player(-1.5);
            var sled = yard.spawn(SledContent.REINDEER_SLEIGH, 0, 0);
            var deer = yard.spawn(HerdContent.REINDEER, 0, 2, new java.util.UUID(0x5245494E, 71002));
            h.assertTrue("field_a".equals(WildlifeMorphs.form("reindeer", deer)), "fresh white nose");
            yard.lead(driver, deer);
            yard.click(driver, sled, false);
            yard.heldBy(sled, deer);
            var save = yard.save(deer);
            var savedSled = yard.save(sled);
            deer.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            sled.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            sled = (Sled) yard.restore(sled, savedSled);
            var restored = (Mob) yard.restore(deer, save);
            Leashable.tickLeash(h.getLevel(), restored);
            sled.tick();
            yard.heldBy(sled, restored);
            h.assertTrue("field_a".equals(WildlifeMorphs.form("reindeer", restored)), "hitched white nose");
            yard.click(driver, sled, true);
            yard.heldBy(driver, restored);
            h.assertTrue("field_a".equals(WildlifeMorphs.form("reindeer", restored)), "released white nose");
        }
        h.succeed();
    }

    @GameTest
    public void releaseBeforeFirstLeashTickKeepsThePaidLead(GameTestHelper h) {
        try (var yard = new Yard(h)) {
            var owner = yard.player(-1.5);
            var sled = yard.spawn(SledContent.DOG_SLED, 0, 0);
            var dog = yard.wolf(owner, 0, 2);
            yard.lead(owner, dog);
            yard.click(owner, sled, false);
            yard.heldBy(sled, dog);
            var tag = yard.save(dog);
            dog.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            var restored = (Wolf) yard.restore(dog, tag);
            h.assertTrue(restored.mayBeLeashed() && !restored.isLeashed(), "expect unresolved saved tether");
            yard.click(owner, sled, true);
            Leashable.tickLeash(h.getLevel(), restored);
            sled.tick();
            h.assertTrue(sled.towPoint(restored) == null, "released animal cannot still tow");
            yard.heldBy(owner, restored);
        }
        h.succeed();
    }

    @GameTest
    public void returningDogCannotAttachToAnotherKeepersTeam(GameTestHelper h) {
        try (var yard = new Yard(h)) {
            var owner = yard.player(-1.5);
            var other = yard.player(1.5);
            var sled = yard.spawn(SledContent.DOG_SLED, 0, 0);
            var dog = yard.wolf(owner, -.7, 2);
            yard.lead(owner, dog);
            yard.click(owner, sled, false);
            yard.heldBy(sled, dog);
            var tag = yard.save(dog);
            dog.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            yard.click(owner, sled, true);
            var replacement = yard.wolf(other, .7, 2);
            yard.lead(other, replacement);
            yard.click(other, sled, false);
            yard.heldBy(sled, replacement);
            var restored = (Wolf) yard.restore(dog, tag);
            Leashable.tickLeash(h.getLevel(), restored);
            sled.tick();
            h.assertTrue(replacement.getLeashHolder() == sled && sled.towPoint(replacement) != null,
                    "the second keeper must retain the new team");
            h.assertTrue(sled.towPoint(restored) == null && (restored.getLeashHolder() == owner
                    || !restored.mayBeLeashed()), "no stray leash to another keeper's sled");
            yard.looseLeads(restored.isLeashed() ? 0 : 1);
        }
        h.succeed();
    }

    @GameTest
    public void dogSledDismountAvoidsDeepDrifts(GameTestHelper h) {
        powderExit(h, false);
    }

    @GameTest
    public void reindeerSleighDismountAvoidsSnowloggedPowder(GameTestHelper h) {
        powderExit(h, true);
    }

    private static void powderExit(GameTestHelper h, boolean deer) {
        try (var yard = new Yard(h)) {
            var driver = yard.player(-1.5);
            var guest = yard.player(-2.5);
            var sled = yard.spawn(deer ? SledContent.REINDEER_SLEIGH : SledContent.DOG_SLED, -.25, 0);
            sled.setYRot(0);
            Mob animal = deer ? yard.spawn(HerdContent.REINDEER, -.25, 2.5) : yard.wolf(driver, -.25, 2.2);
            yard.lead(driver, animal);
            yard.click(driver, sled, false);
            yard.click(driver, sled, false);
            yard.click(guest, sled, false);
            h.assertTrue(driver.getVehicle() == sled && guest.getVehicle() == sled, "both riders aboard");

            var level = h.getLevel();
            var first = sled.blockPosition().east();
            if (deer) level.setBlockAndUpdate(first.below(), Blocks.GRASS_BLOCK.defaultBlockState());
            var cover = deer ? WorldgenContent.SNOWLOGGED_VEGETATION.defaultBlockState()
                    .setValue(SnowloggedVegetationBlock.KIND, SnowloggedVegetationBlock.Kind.POWDER)
                    : WorldgenContent.POWDER_SNOW_LAYER.defaultBlockState();
            var layers = deer ? SnowloggedVegetationBlock.LAYERS : PowderSnowLayerBlock.LAYERS;
            level.setBlockAndUpdate(first, cover.setValue(layers, 5));
            guest.stopRiding();
            h.assertTrue(guest.blockPosition().equals(sled.blockPosition().west(2)) && driver.getVehicle() == sled,
                    "guest uses clear side and driver stays seated");
            h.assertTrue(level.getBlockState(first).equals(cover.setValue(layers, 5)), "drift intact");
            level.setBlockAndUpdate(first, cover.setValue(layers, 4));
            driver.stopRiding();
            h.assertTrue(driver.blockPosition().equals(first), "shallow powder keeps the usual exit");
            yard.heldBy(sled, animal);
            yard.looseLeads(0);
        }
        h.succeed();
    }

    @GameTest
    public void stormPowderFreezingDepthIsNotSafeTowGround(GameTestHelper h) {
        var feet = h.absolutePos(new BlockPos(3, 2, 3));
        var next = feet.east();
        var level = h.getLevel();
        level.setBlockAndUpdate(feet.below(), Blocks.SNOW_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(next.below(), Blocks.SNOW_BLOCK.defaultBlockState());
        var wolf = new net.minecraft.world.phys.AABB(.2, 0, .2, .8, .85, .8).move(feet);
        var deer = new net.minecraft.world.phys.AABB(.025, 0, .025, .975, 1.85, .975).move(feet);
        for (int n : new int[]{4, 5, 8}) {
            var state = org.realisticworldgen.fabric.WorldgenContent.POWDER_SNOW_LAYER.defaultBlockState()
                    .setValue(org.realisticworldgen.fabric.PowderSnowLayerBlock.LAYERS, n);
            level.setBlockAndUpdate(next, state);
            h.assertTrue(level.getBlockState(next).equals(state), "storm powder did not survive");
            var expected = n < 5 ? TowGoal.Passage.WALK : TowGoal.Passage.BLOCKED;
            for (var box : List.of(wolf, deer)) {
                h.assertTrue(TowGoal.passage(level, box, new Vec3(.48, 0, 0), .6, true) == expected,
                        "unexpected tow decision on " + n + " layers at " + box);
            }
        }
        h.succeed();
    }


    private static void roundTrip(GameTestHelper h, boolean dogs) {
        try (var yard = new Yard(h)) {
            var driver = yard.player(-1.5);
            var guest = yard.player(1.5);
            var type = dogs ? SledContent.DOG_SLED : SledContent.REINDEER_SLEIGH;
            var sled = yard.spawn(type, 0, 0);
            Mob animal = dogs ? yard.wolf(driver, 0, 2) : yard.spawn(HerdContent.REINDEER, 0, 2);
            yard.lead(driver, animal);
            yard.click(driver, sled, false);
            yard.heldBy(sled, animal);
            var savedSled = yard.save(sled);
            var savedAnimal = yard.save(animal);
            animal.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            sled.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            yard.looseLeads(0);

            var level = h.getLevel();
            Sled restored;
            Mob puller;
            if (dogs) {
                puller = (Mob) yard.restore(animal, savedAnimal);
                Leashable.tickLeash(level, puller);
                h.assertTrue(puller.mayBeLeashed() && !puller.isLeashed(), "missing sled leaves pending UUID");
                var owner = ((Wolf) puller).getOwnerReference();
                h.assertTrue(owner != null && owner.matches(driver), "wolf keeps its owner");
                restored = (Sled) yard.restore(sled, savedSled);
            } else {
                restored = (Sled) yard.restore(sled, savedSled);
                restored.tick();
                yard.looseLeads(0);
                puller = (Mob) yard.restore(animal, savedAnimal);
            }
            Leashable.tickLeash(level, puller);
            restored.tick();
            yard.heldBy(restored, puller);
            yard.click(guest, restored, true);
            yard.heldBy(restored, puller);
            yard.click(driver, restored, true);
            yard.heldBy(driver, puller);
            // Handoff the same paid lead to a fresh vehicle. Old roster cleanup cannot take it back.
            var next = yard.spawn(type, 0, -2);
            yard.click(driver, next, false);
            restored.tick();
            yard.heldBy(next, puller);
            yard.click(driver, next, true);
            yard.heldBy(driver, puller);
            yard.click(driver, next, false);
            restored.kill(level);
            yard.heldBy(next, puller);
            next.kill(level);
            h.assertTrue(puller.isAlive() && !puller.mayBeLeashed(), "destroying the current holder frees the animal");
            yard.looseLeads(1);
        }
        h.succeed();
    }

    private static final class Yard implements AutoCloseable {
        private final GameTestHelper h;
        private final Vec3 center;
        private final List<ServerPlayer> players = new ArrayList<>();
        private final List<Entity> entities = new ArrayList<>();

        Yard(GameTestHelper h) {
            this.h = h;
            center = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 3)));
            for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) h.setBlock(x, 1, z, Blocks.SNOW_BLOCK);
            looseLeads(0);
        }

        @SuppressWarnings("removal") // 26.4.1 test connection plus a player registered in this level.
        ServerPlayer player(double x) {
            var p = h.makeMockServerPlayerInLevel();
            players.add(p);
            p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            p.setGameMode(GameType.SURVIVAL);
            p.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
            p.snapTo(center.add(x, 0, 0));
            return p;
        }

        <T extends Entity> T spawn(EntityType<T> type, double x, double z) {
            return spawn(type, x, z, null);
        }

        <T extends Entity> T spawn(EntityType<T> type, double x, double z, java.util.UUID id) {
            T e = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
            if (id != null) e.setUUID(id);
            e.snapTo(center.add(x, 0, z));
            e.setOnGround(true);
            h.assertTrue(h.getLevel().addFreshEntity(e), "spawn " + type);
            entities.add(e);
            return e;
        }

        Wolf wolf(ServerPlayer owner, double x, double z) {
            var wolf = spawn(EntityTypes.WOLF, x, z);
            wolf.tame(owner);
            wolf.setOrderedToSit(false);
            wolf.setInSittingPose(false);
            return wolf;
        }

        void lead(ServerPlayer p, Mob animal) {
            h.assertTrue(p.getMainHandItem().isEmpty() && !animal.mayBeLeashed(), "new hand-held lead");
            p.setItemInHand(MAIN_HAND, new ItemStack(Items.LEAD));
            p.interactOn(animal, MAIN_HAND, Vec3.ZERO);
            h.assertTrue(p.getMainHandItem().isEmpty() && animal.getLeashHolder() == p, "one Survival lead spent");
        }

        void click(ServerPlayer p, Sled sled, boolean release) {
            h.assertTrue(p.getMainHandItem().isEmpty(), "empty hand at vehicle");
            p.setShiftKeyDown(release);
            try {
                p.interactOn(sled, MAIN_HAND, Vec3.ZERO);
            } finally {
                p.setShiftKeyDown(false);
            }
        }

        void heldBy(Entity holder, Mob... team) {
            for (var animal : team) h.assertTrue(animal.getLeashHolder() == holder, "expected " + holder
                    + " for " + animal + " but found " + animal.getLeashHolder());
            looseLeads(0);
        }

        List<ItemEntity> drops() {
            return h.getLevel().getEntitiesOfClass(ItemEntity.class, h.getBounds(), e -> e.getItem().is(Items.LEAD));
        }

        void looseLeads(int expected) {
            int dropped = drops().stream().mapToInt(e -> e.getItem().getCount()).sum();
            for (var player : players) h.assertTrue(player.getInventory().countItem(Items.LEAD) == 0,
                    "linked animals must not also refund inventory leads");
            h.assertTrue(dropped == expected, "expected " + expected + " loose leads, found " + dropped);
        }

        CompoundTag save(Entity e) {
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, h.getLevel().registryAccess());
            h.assertTrue(e.save(out), "save " + e.getType());
            return out.buildResult();
        }

        Entity restore(Entity original, CompoundTag data) {
            var level = h.getLevel();
            h.assertTrue(level.getEntity(original.getUUID()) == null, "unloaded identity released");
            var in = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data);
            var copy = EntityType.loadEntityRecursive(in, level, EntitySpawnReason.LOAD, EntityProcessor.NOP);
            h.assertTrue(copy != null && copy.getType() == original.getType() && copy.getUUID().equals(original.getUUID())
                    && level.addFreshEntity(copy), "restore saved type and identity");
            entities.add(copy);
            return copy;
        }

        @Override public void close() {
            try {
                for (var e : entities) if (e instanceof Mob mob && !mob.isRemoved()) mob.removeLeash();
                for (var e : entities) if (!e.isRemoved()) e.discard();
                drops().forEach(Entity::discard);
            } finally {
                for (var player : players) h.getLevel().getServer().getPlayerList().remove(player);
            }
        }
    }
}
