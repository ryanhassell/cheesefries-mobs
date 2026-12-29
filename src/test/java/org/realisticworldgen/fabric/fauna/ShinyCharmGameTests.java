package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Markings;
import net.minecraft.world.entity.animal.equine.Variant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.treedecorators.BeehiveDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public class ShinyCharmGameTests {
    @GameTest
    public void forkedZebraKeepsOneDecisionFromBirthThroughReloadAndGrowth(GameTestHelper h) {
        var level = h.getLevel();
        String species = "plains_zebra";
        record Trial(int low, String expected, boolean foal) {}
        for (var trial : List.of(new Trial(29, "field_a", true), new Trial(97, "field_a", false),
                new Trial(4, "base", false), new Trial(77, "warm", true), new Trial(18000, "shiny", true))) {
            var zebra = PlainsZebraContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            zebra.setUUID(new UUID(0x714752, trial.low()));
            zebra.setBaby(trial.foal());
            zebra.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 2))), 0, 0);
            // Simulate an undecided resident from before the new marking.
            var resident = FormLifecycleGameTests.reload(h, zebra);
            ShinyCharm.onSpawn(level, resident);
            h.assertTrue(WildlifeJournal.form(species, resident).equals(
                    trial.expected().equals("field_a") ? "base" : trial.expected()), "resident " + trial);
            h.assertTrue(level.addFreshEntity(zebra), "admit " + trial);
            try {
                h.assertTrue(WildlifeJournal.form(species, zebra).equals(trial.expected()), "fresh " + trial);
                var restored = (PlainsZebra) FormLifecycleGameTests.reload(h, zebra);
                restored.setAge(0);
                ShinyCharm.onSpawn(level, restored);
                h.assertTrue(WildlifeJournal.form(species, restored).equals(trial.expected())
                        && RareCoat.present(restored) == trial.expected().equals("shiny")
                        && java.util.Objects.equals(WildlifeMorphs.palette(restored),
                                WildlifeMorphs.palette(species, trial.expected())), "adult " + trial);
            } finally {
                zebra.discard();
            }
        }
        h.succeed();
    }

    private static final Identifier ID = Identifier.parse("realistic_worldgen:shiny_charm");

    @GameTest
    public void starRecipeAndInventoryUnlock(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var player = h.makeMockServerPlayerInLevel();
        var star = new ItemStack(Items.NETHER_STAR);
        var gold = new ItemStack(Items.GOLD_INGOT);
        var string = new ItemStack(Items.STRING);
        var key = ResourceKey.create(Registries.RECIPE, ID);
        var recipe = server.getRecipeManager().byKey(key).orElseThrow();
        var grid = CraftingInput.of(3, 3, List.of(string, gold, string, gold, star, gold, ItemStack.EMPTY, gold, ItemStack.EMPTY));
        var match = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        var result = match.value().assemble(grid);
        h.assertTrue(match.id().equals(recipe.id()) && result.is(BuiltInRegistries.ITEM.getOptional(ID).orElseThrow())
                && result.getCount() == 1 && result.getMaxStackSize() == 1, "craft one unstackable charm");
        var cheap = CraftingInput.of(3, 3, List.of(string, gold, string, gold, gold, gold, ItemStack.EMPTY, gold, ItemStack.EMPTY));
        h.assertFalse(match.value().matches(cheap, level), "the star is essential");
        player.setGameMode(GameType.SURVIVAL);
        h.assertFalse(player.getRecipeBook().contains(key), "not learned before star");
        player.getInventory().setItem(2, star.copy());
        player.inventoryMenu.broadcastChanges();
        h.assertTrue(player.getRecipeBook().contains(key), "recipe learned on obtaining a Nether Star");
        h.succeed();
    }

    private static <E extends Entity> E add(GameTestHelper h, EntityType<E> type, Vec3 pos, int seed, int roll) {
        var animal = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
        if (animal instanceof net.minecraft.world.entity.animal.fox.Fox fox) {
            fox.setComponent(DataComponents.FOX_VARIANT, net.minecraft.world.entity.animal.fox.Fox.Variant.RED);
        }
        animal.setUUID(new UUID(seed, Long.MIN_VALUE + 1000 + roll));
        animal.snapTo(pos, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(animal), "insert animal " + seed);
        return animal;
    }

    @GameTest
    public void generatedCoatUsesTheProtoChunkAndSurvivesAdmissionAndReload(GameTestHelper h) {
        var level = h.getLevel();
        var feet = new BlockPos(2, 2, 2);
        var pos = h.absolutePos(feet);
        h.setBlock(feet.below(), Blocks.STONE);
        var center = ChunkPos.containing(pos);
        var chunk = new ProtoChunk(center, UpgradeData.EMPTY, level,
                PalettedContainerFactory.create(level.registryAccess()), null);
        chunk.setBlockState(pos.below(), Blocks.RED_SAND.defaultBlockState());

        // Give vanilla's WorldGenRegion a single isolated center, never a server-owned chunk.
        var holder = new GenerationChunkHolder(center) {
            @Override public ProtoChunk getChunkIfPresentUnchecked(ChunkStatus status) { return chunk; }
            @Override protected void addSaveDependency(java.util.concurrent.CompletableFuture<?> future) {}
            @Override public int getTicketLevel() { return 0; }
            @Override public int getQueueLevel() { return 0; }
        };
        var cache = StaticCache2D.<GenerationChunkHolder>create(center.x(), center.z(), 0, (x, z) -> holder);
        var region = new WorldGenRegion(level, cache, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.SPAWN), chunk);
        var type = HornedLizardContent.TYPE;
        var animal = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
        animal.setUUID(new UUID(0x5a11, 0x5a15)); // ordinary draw 4, native without a local bias
        animal.snapTo(Vec3.atBottomCenterOf(pos));
        animal.finalizeSpawn(region, level.getCurrentDifficultyAt(pos), EntitySpawnReason.CHUNK_GENERATION, null);
        h.assertTrue(ShinyCharm.coat(animal) == 0 && ShinyCharm.localChoice(animal, level, null) == 2,
                "UUID alone gives base, live stone gives gray");
        ShinyCharm.insertGenerated(region, animal, () -> region.addFreshEntityWithPassengers(animal));
        var rows = chunk.getEntities();
        var key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
        h.assertTrue(rows.size() == 1 && rows.getFirst().getCompoundOrEmpty(key)
                .getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == 1 && ShinyCharm.coat(animal) == 0,
                "only the new proto record receives the red-sand decision");

        var inputs = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows);
        level.addWorldGenChunkEntities(EntityType.loadEntitiesRecursive(inputs, level, EntitySpawnReason.LOAD));
        var admitted = level.getEntity(animal.getUUID());
        h.assertTrue(admitted instanceof HornedLizard, "generated identity admitted");
        Entity restored;
        try {
            h.assertTrue("warm".equals(WildlifeJournal.form("texas_horned_lizard", admitted)),
                    "generated appearance visible before any fresh insertion");
            restored = FormLifecycleGameTests.reload(h, admitted);
        } finally {
            admitted.discard();
        }
        h.assertTrue(level.addFreshEntity(restored), "saved identity reinserted");
        try {
            h.assertTrue(ShinyCharm.coat(restored) == 1, "saved red-sand result survives on stone");
        } finally {
            restored.discard();
        }

        // The worker object was never marked. Its own save mirrors an older UUID-only resident.
        var legacy = FormLifecycleGameTests.reload(h, animal);
        h.assertTrue(level.addFreshEntity(legacy), "old identity reinserted");
        try {
            h.assertTrue(ShinyCharm.coat(legacy) == 0, "an old resident cannot gain the stone marking");
        } finally {
            legacy.discard();
        }
        h.succeed();
    }

    @GameTest
    public void markedBrownFoalsKeepOneDecisionAcrossGrowth(GameTestHelper h) {
        var level = h.getLevel();
        record Case(int low, Markings marks, String expected) {}
        for (var trial : List.of(new Case(5301, Markings.BLACK_DOTS, "real_a"),
                new Case(5364, Markings.WHITE_FIELD, "real_b"),
                new Case(5000, Markings.NONE, "brown"))) {
            var foal = EntityTypes.HORSE.create(level, EntitySpawnReason.COMMAND);
            // Set the native layer as breeding does. Loading a tag denotes an existing animal.
            try {
                var set = Horse.class.getDeclaredMethod("setVariantAndMarkings", Variant.class, Markings.class);
                set.setAccessible(true);
                set.invoke(foal, Variant.BROWN, trial.marks());
            } catch (ReflectiveOperationException ex) {
                throw new AssertionError(ex);
            }
            foal.setUUID(new UUID(0x7123, trial.low()));
            foal.setBaby(true);
            foal.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 2))), 0, 0);
            var old = (Horse) FormLifecycleGameTests.reload(h, foal);
            old.setAge(0);
            ShinyCharm.onSpawn(level, old);
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            h.assertTrue(old.save(out), "horse fixture");
            var tag = out.buildResult();
            String attachments = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
            var data = tag.getCompoundOrEmpty(attachments);
            h.assertFalse(data.contains(ShinyCharm.COAT_KEY), "reinserted old animal remains undecided");
            data.putByte(ShinyCharm.COAT_KEY, (byte) 6);
            tag.put(attachments, data);
            var prior = EntityTypes.HORSE.create(level, EntitySpawnReason.LOAD);
            prior.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
            h.assertTrue("brown".equals(WildlifeJournal.form("minecraft_horse", prior))
                    && prior.getMarkings() == trial.marks(), "prior byte 6 never unlocks Bay roan");
            h.assertTrue("brown".equals(WildlifeJournal.form("minecraft_horse", old)), "old foal stays native");
            h.assertTrue(level.addFreshEntity(foal), "insert fresh foal");
            try {
                var adult = (Horse) FormLifecycleGameTests.reload(h, foal);
                adult.setAge(0);
                h.assertTrue(foal.isBaby() && !adult.isBaby(), "age transition");
                for (var horse : List.of(foal, adult)) {
                    h.assertTrue(horse.getVariant() == Variant.BROWN && horse.getMarkings() == trial.marks()
                            && trial.expected().equals(WildlifeJournal.form("minecraft_horse", horse)),
                            "kept coat and markings " + trial);
                }
            } finally {
                foal.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void oneSpawnDecisionPersistsThroughInventoryChangesBucketsAndReload(GameTestHelper h) {
        var level = h.getLevel();
        // Stay outside the ranges of unrelated mock players in the same batch.
        var pos = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 238, 2)));
        var player = h.makeMockServerPlayerInLevel();
        player.snapTo(pos, 0, 0);
        h.assertTrue(level.players().stream().filter(p -> p.distanceToSqr(pos) <= 128 * 128).count() == 1,
                "isolated test player " + player.position() + " at " + pos);
        var item = BuiltInRegistries.ITEM.getOptional(ID).orElseThrow();
        var miss = add(h, EntityTypes.FOX, pos, 7820, 1);
        h.assertFalse(RareCoat.present(miss), "without the charm only roll zero wins");
        player.getInventory().setItem(26, new ItemStack(item));
        h.assertTrue(ShinyCharm.carries(player), "main inventory counts");
        ShinyCharm.onSpawn(level, miss);
        h.assertFalse(RareCoat.present(miss), "no second chance after a miss");
        var saved = FormLifecycleGameTests.reload(h, miss);
        ShinyCharm.onSpawn(level, saved);
        h.assertFalse(RareCoat.present(saved), "stored miss survives reload");
        miss.discard();
        for (int i = 0; i < 5; i++) {
            var fox = add(h, EntityTypes.FOX, pos, 7830+i, i);
            h.assertTrue(RareCoat.present(fox) == (i < 4), "red fox roll " + i);
            h.assertTrue(RareCoat.present(FormLifecycleGameTests.reload(h, fox)) == (i < 4), "save " + i);
            fox.discard();
        }
        // Dropping a UUID in a bucket cannot turn a miss into a new field roll.
        var fish = add(h, EntityTypes.COD, pos, 7840, 5);
        var caught = fish.getBucketItemStack();
        fish.saveToBucketTag(caught);
        String color = WildlifeJournal.form("minecraft_cod", fish);
        fish.discard();
        var released = EntityTypes.COD.create(level, EntitySpawnReason.BUCKET);
        released.setUUID(new UUID(7821, 0));
        released.loadFromBucketTag(caught.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
        released.snapTo(pos, 0, 0);
        h.assertTrue(level.addFreshEntity(released) && color.equals(WildlifeJournal.form("minecraft_cod", released))
                && !RareCoat.present(released), "fresh identity cannot upgrade a bucketed fish");
        released.discard();
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(item));
        player.getInventory().setItem(2, new ItemStack(item));
        var ordinary = add(h, EntityTypes.FOX, pos, 7861, 4);
        h.assertFalse(RareCoat.present(ordinary), "three charms are still one bonus");
        ordinary.discard();
        player.getInventory().setItem(26, ItemStack.EMPTY);
        player.getInventory().setItem(2, ItemStack.EMPTY);
        h.assertTrue(ShinyCharm.carries(player), "offhand counts");
        var otter = add(h, org.realisticworldgen.fabric.StreamLife.RIVER_OTTER, pos, 7862, 2);
        h.assertTrue(WildlifeJournal.form("river_otter", otter).equals("shiny"), "offhand promotes river otter");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        h.assertTrue(RareCoat.present(otter) && RareCoat.present(FormLifecycleGameTests.reload(h, otter)),
                "unequipping cannot take away a promoted coat");
        otter.discard();
        // The multiplayer case must share this test. Separate tests can otherwise see
        // one another's temporary players within the selection radius.
        eligiblePlayersShareOneDeterministicChoice(h, pos, player);
        h.succeed();
    }

    private static void eligiblePlayersShareOneDeterministicChoice(GameTestHelper h, Vec3 pos, ServerPlayer a) {
        // GameTestHelper's mock always reports CREATIVE, even after setGameMode.
        var server = h.getLevel().getServer();
        var profile = new com.mojang.authlib.GameProfile(UUID.randomUUID(), "CharmWatcher");
        var login = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
        var b = new ServerPlayer(server, h.getLevel(), profile, login.clientInformation());
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
        try {
            server.getPlayerList().placeNewPlayer(connection, b, login);
            b.setGameMode(GameType.SURVIVAL);
            checkPair(h, pos, a, b);
        } finally {
            server.getPlayerList().remove(a);
            server.getPlayerList().remove(b);
            channel.finishAndReleaseAll();
        }
    }

    // Keep the same multiplayer test radius and player cleanup as the other charm cases.
    private static void checkOpossumPair(GameTestHelper h, Vec3 pos, ServerPlayer owner, int mask, ItemStack charm) {
        var level = h.getLevel();
        var center = ChunkPos.containing(BlockPos.containing(pos));
        var biome = level.registryAccess().lookupOrThrow(Registries.BIOME)
                .getOrThrow(net.minecraft.world.level.biome.Biomes.BIRCH_FOREST);
        var chunk = new ProtoChunk(center, UpgradeData.EMPTY, level,
                PalettedContainerFactory.create(level.registryAccess()), null);
        chunk.fillBiomes((x, y, z) -> biome);
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        var holder = new GenerationChunkHolder(center) {
            @Override public ProtoChunk getChunkIfPresentUnchecked(ChunkStatus status) { return chunk; }
            @Override protected void addSaveDependency(java.util.concurrent.CompletableFuture<?> future) {}
            @Override public int getTicketLevel() { return 0; }
            @Override public int getQueueLevel() { return 0; }
        };
        var cache = StaticCache2D.<GenerationChunkHolder>create(center.x(), center.z(), 0, (x, z) -> holder);
        var region = new WorldGenRegion(level, cache, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.SPAWN), chunk);
        for (int roll = 0; roll <= 4; roll++) {
            long low = 1000L * (mask + 1) + roll;
            var id = new UUID(6 ^ low, low); // ordinary bucket 6, independent Cinnamon residue
            var birth = OpossumContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            birth.setUUID(id);
            birth.snapTo(pos);
            var unmarked = FormLifecycleGameTests.reload(h, birth);
            ShinyCharm.onSpawn(level, unmarked);
            h.assertTrue(ShinyCharm.coat(unmarked) == (roll == 0 ? 3 : 0), "legacy UUID stays unchanged");
            boolean rare = roll == 0 || mask != 0 && roll <= 3;
            ShinyCharm.onSpawn(level, birth);
            h.assertTrue(RareCoat.present(birth) == rare, "live Cinnamon priority " + mask + "/" + roll);

            var generated = OpossumContent.TYPE.create(level, EntitySpawnReason.CHUNK_GENERATION);
            generated.snapTo(pos);
            generated.setUUID(id);
            generated.setBaby(true);
            generated.setParent(owner.getUUID());
            ShinyCharm.insertGenerated(region, generated, () -> region.addFreshEntityWithPassengers(generated));
            var row = chunk.getEntities().getLast();
            h.assertTrue(row.getBooleanOr(Opossum.PENDING_CHARM, false) == (roll >= 1 && roll <= 3),
                    "only the three bonus residues await players");
            if (roll == 1 && mask == 3) {
                var prior = row.copy();
                prior.remove(Opossum.PENDING_CHARM);
                var key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
                for (byte old = 0; old <= 3; old++) {
                    prior.getCompoundOrEmpty(key).putByte(ShinyCharm.COAT_KEY, old);
                    var legacy = OpossumContent.TYPE.create(level, EntitySpawnReason.LOAD);
                    legacy.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), prior));
                    ShinyCharm.onSpawn(level, legacy);
                    h.assertTrue(ShinyCharm.coat(legacy) == old, "prior saved opossum " + old);
                }
            }
            var pup = OpossumContent.TYPE.create(level, EntitySpawnReason.LOAD);
            pup.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), row));
            h.assertTrue(ShinyCharm.coat(pup) == (roll == 0 ? 3 : 1), "birch record before admission");
            h.assertTrue(level.addFreshEntity(pup), "admit generated opossum");
            String form = rare ? "shiny" : "warm";
            h.assertTrue(form.equals(WildlifeJournal.form("opossum", pup)) && RareCoat.present(pup) == rare,
                    "generated Cinnamon priority " + mask + "/" + roll);
            if (mask == 0) owner.setItemInHand(InteractionHand.OFF_HAND, charm.copy());
            ShinyCharm.onSpawn(level, pup);
            var adult = (Opossum) FormLifecycleGameTests.reload(h, pup);
            adult.setAge(0);
            adult.snapTo(pos.add(0, 12, 0));
            ShinyCharm.onSpawn(level, adult);
            h.assertTrue(form.equals(WildlifeJournal.form("opossum", adult)) && owner.getUUID().equals(adult.parent()),
                    "new carrier, change of habitat, reload and growth preserve the family record");
            pup.discard();
            if (mask == 0) owner.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
    }

    private static void checkZebraPair(GameTestHelper h, Vec3 pos, int mask) {
        var level = h.getLevel();
        var center = ChunkPos.containing(BlockPos.containing(pos));
        var chunk = new ProtoChunk(center, UpgradeData.EMPTY, level,
                PalettedContainerFactory.create(level.registryAccess()), null);
        var holder = new GenerationChunkHolder(center) {
            @Override public ProtoChunk getChunkIfPresentUnchecked(ChunkStatus status) { return chunk; }
            @Override protected void addSaveDependency(java.util.concurrent.CompletableFuture<?> future) {}
            @Override public int getTicketLevel() { return 0; }
            @Override public int getQueueLevel() { return 0; }
        };
        var cache = StaticCache2D.<GenerationChunkHolder>create(center.x(), center.z(), 0, (x, z) -> holder);
        var region = new WorldGenRegion(level, cache, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.SPAWN), chunk);
        var key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
        // The four reserved residues and the existing warm zebra (112) all hit field draw one.
        for (int low : new int[]{0, 31001, 1002, 14003, 112, 5, 29, 4}) {
            var id = new UUID(0x714752, low);
            boolean rare = low == 0 || mask != 0 && low % 1000 < 4;
            String expected = rare ? "shiny" : low == 112 ? "warm" : low == 29 ? "field_a" : "base";
            var live = PlainsZebraContent.TYPE.create(level, EntitySpawnReason.BREEDING);
            live.setUUID(id);
            live.setBaby(true);
            live.snapTo(pos);
            ShinyCharm.onSpawn(level, live);
            var herd = PlainsZebraContent.TYPE.create(level, EntitySpawnReason.CHUNK_GENERATION);
            herd.setUUID(id);
            herd.setBaby(true);
            herd.snapTo(pos);
            ShinyCharm.insertGenerated(region, herd, () -> region.addFreshEntityWithPassengers(herd));
            var row = chunk.getEntities().getLast();
            int saved = row.getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            h.assertTrue(saved == (low == 29 ? 9 : low == 5 || low == 4 ? 8 : -1), "zebra proto slot " + low);
            var admitted = PlainsZebraContent.TYPE.create(level, EntitySpawnReason.LOAD);
            admitted.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), row));
            for (var foal : List.of(live, admitted)) {
                ShinyCharm.onSpawn(level, foal);
                h.assertTrue(foal.isBaby() && expected.equals(WildlifeJournal.form("plains_zebra", foal))
                        && RareCoat.present(foal) == rare, "zebra priority " + mask + "/" + low);
            }
            if (low != 5) continue;
            // Replay the southern result on the flat test level, then grow and reload far from its birth column.
            var local = row.copy();
            local.getCompoundOrEmpty(key).putByte(ShinyCharm.COAT_KEY, ShinyCharm.zebraChoice(id, () -> true));
            var moved = PlainsZebraContent.TYPE.create(level, EntitySpawnReason.LOAD);
            moved.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), local));
            h.assertTrue(moved.isBaby() && "warm".equals(WildlifeJournal.form("plains_zebra", moved)), "shadow foal");
            moved.setAge(0);
            moved.snapTo(pos.add(250, 0, 0));
            var adult = FormLifecycleGameTests.reload(h, moved);
            ShinyCharm.onSpawn(level, adult);
            h.assertTrue("warm".equals(WildlifeJournal.form("plains_zebra", adult))
                    && "plains_zebra.warm".equals(WildlifeMorphs.skinPalette(adult).design())
                    && !RareCoat.present(adult), "stored shadow stripes outlast the birthplace");
        }
    }

    private static void checkPair(GameTestHelper h, Vec3 pos, ServerPlayer a, ServerPlayer b) {
        var charm = new ItemStack(BuiltInRegistries.ITEM.getOptional(ID).orElseThrow());
        var level = h.getLevel();
        a.snapTo(pos, 0, 0);
        b.snapTo(pos.add(0, -45, 0), 0, 0);
        for (int mask = 0; mask < 4; mask++) {
            a.setItemInHand(InteractionHand.OFF_HAND, (mask & 1) != 0 ? charm.copy() : ItemStack.EMPTY);
            b.getInventory().setItem(3, (mask & 2) != 0 ? charm.copy() : ItemStack.EMPTY);
            checkZebraPair(h, pos, mask);
            checkOpossumPair(h, pos, a, mask, charm);
            // The same four carrier masks cover both calf and adult admission. Low values
            // 1..4 would otherwise give netted lower legs, and 16 is an ordinary base.
            for (boolean walrus : new boolean[]{true, false}) for (int low : new int[]{0, 1, 2, 3, 4, 16}) {
                var type = walrus ? org.realisticworldgen.fabric.PackIceLife.WALRUS : GiraffeContent.GIRAFFE;
                var animal = type.create(level, EntitySpawnReason.NATURAL);
                animal.setUUID(new UUID(74, low));
                animal.snapTo(pos);
                animal.setBaby((low & 1) != 0);
                boolean rare = low == 0 || mask != 0 && low < 4;
                boolean netted = !walrus && !rare && low < 16;
                int expected = rare ? (walrus ? 17 : 18) : netted ? 1 : 0;
                String form = rare ? "shiny" : netted ? "warm" : "base";
                var resident = FormLifecycleGameTests.reload(h, animal);
                ShinyCharm.onSpawn(level, resident);
                FormLifecycleGameTests.checkWalrusOrGiraffe(h, resident, -1,
                        !walrus && low != 0 && low < 16 ? "warm" : "base");
                ShinyCharm.onSpawn(level, animal);
                FormLifecycleGameTests.checkWalrusOrGiraffe(h, animal, expected, form);
                animal.setUUID(new UUID(0, rare ? 4 : 0));
                animal.setAge(0);
                ShinyCharm.onSpawn(level, animal);
                FormLifecycleGameTests.checkWalrusOrGiraffe(h, FormLifecycleGameTests.reload(h, animal), expected, form);
            }
            // Each band has the same standard residues and a different native colour.
            for (int band : new int[]{0, 66000, 132000, 197000}) for (int roll = 0; roll < 5; roll++) {
                var star = StarfishContent.STARFISH.create(level, EntitySpawnReason.NATURAL);
                star.setUUID(new UUID(0x53544152, band + roll));
                star.setPos(pos);
                star.settle(Double.NaN, p -> false);
                var nativeColour = star.variant();
                var ordinary = nativeColour.name().toLowerCase(java.util.Locale.ROOT);
                boolean purple = band == 66000;
                boolean seven = purple && (roll == 0 || mask != 0 && roll < 4);
                h.assertTrue((nativeColour == Starfish.Variant.OCHRE_PURPLE) == purple
                        && WildlifeMorphs.eligible(star) == purple && !RareCoat.present(star), "native host " + band);
                ShinyCharm.onSpawn(level, star);
                // A live sprite changing pose, UUID or being offered another roll must keep the decision.
                star.setAlt(true);
                star.setUUID(new UUID(0x53544152, seven ? 66004 : 66000));
                ShinyCharm.onSpawn(level, star);
                h.assertTrue(star.variant() == nativeColour && star.spriteVariant() == nativeColour.ordinal()
                        && RareCoat.present(star) == seven && !star.shouldBeSaved()
                        && WildlifeJournal.form("starfish", star).equals(seven ? "shiny" : ordinary)
                        && java.util.Objects.equals(WildlifeMorphs.skinPalette(star),
                                WildlifeMorphs.skinPalette("starfish", seven ? "shiny" : ordinary)),
                        "starfish colour " + band + " carriers " + mask + " roll " + roll);
            }
            for (int roll = 0; roll < 6; roll++) {
                var mob = add(h, EntityTypes.FOX, pos, 8001 + mask * 10 + roll, roll);
                boolean expected = roll == 0 || (mask != 0 && roll < 4);
                h.assertTrue(RareCoat.present(mob) == expected, "carrier mask " + mask + " roll " + roll);
                var selected = switch (mask) {
                    case 0 -> null;
                    case 1 -> a;
                    case 2 -> b;
                    default -> ShinyCharm.preferred(mob.getUUID(), a.getUUID(), b.getUUID()) ? a : b;
                };
                h.assertTrue(ShinyCharm.carrier(level, mob) == selected, "only carriers compete");
                var restored = FormLifecycleGameTests.reload(h, mob);
                h.assertTrue(RareCoat.present(restored) == expected, "saved pair result " + mask + " roll " + roll);
                mob.discard();
            }
            for (float scale : new float[]{1F, 2F}) for (int low : new int[]{39001, 8000, 8003, 12002, 42005}) {
                var fish = CatfishContent.CATFISH.create(level, EntitySpawnReason.NATURAL);
                fish.snapTo(pos);
                fish.setUUID(new UUID(0x143415446L, low));
                fish.setSize(scale);
                int roll = (low ^ 1) % 1000;
                var old = FormLifecycleGameTests.reload(h, fish);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(WildlifeJournal.form("catfish", old).equals(roll == 0 ? "shiny" : "base"),
                        "restored catfish keeps the old result near carriers " + roll);
                ShinyCharm.onSpawn(level, fish);
                boolean rare = roll == 0 || mask != 0 && roll < 4;
                String expected = rare ? "shiny" : roll == 4 && scale == 1F ? "field_a" : "base";
                var restored = FormLifecycleGameTests.reload(h, fish);
                ShinyCharm.onSpawn(level, restored);
                h.assertTrue(RareCoat.present(restored) == rare
                        && WildlifeJournal.form("catfish", restored).equals(expected),
                        "catfish scale " + scale + " carrier mask " + mask + " roll " + roll);
            }

            for (int low : new int[]{29001, 0, 13003, 11002, 37005}) {
                var shark = ReefSharkContent.type().create(level, EntitySpawnReason.NATURAL);
                shark.snapTo(pos);
                shark.setUUID(new UUID(0x152454546L, low));
                int roll = (low ^ 1) % 1000;
                var resident = FormLifecycleGameTests.reload(h, shark);
                ShinyCharm.onSpawn(level, resident);
                h.assertTrue(WildlifeJournal.form("reef_shark", resident).equals(roll == 0 ? "shiny" : "base"),
                        "loaded UUID-only shark keeps its original roll " + roll);
                ShinyCharm.onSpawn(level, shark);
                boolean rare = roll == 0 || mask != 0 && roll < 4;
                String expected = rare ? "shiny" : roll == 4 ? "field_a" : "base";
                var restored = FormLifecycleGameTests.reload(h, shark);
                ShinyCharm.onSpawn(level, restored);
                h.assertTrue(RareCoat.present(restored) == rare
                        && WildlifeJournal.form("reef_shark", restored).equals(expected),
                        "shark carrier mask " + mask + " roll " + roll);
            }

            // All five would draw marbling. Only the last is outside the Aurora window.
            for (int low : new int[]{6000, 3001, 7002, 15003, 7004}) {
                var fish = BrookTroutContent.BROOK_TROUT.create(level, EntitySpawnReason.NATURAL);
                fish.snapTo(pos);
                fish.setUUID(new UUID(0x42524f4f, low));
                ShinyCharm.onSpawn(level, fish);
                int roll = low % 1000;
                boolean rare = roll == 0 || mask != 0 && roll < 4;
                String expected = rare ? "shiny" : roll == 4 ? "field_a" : "base";
                var restored = FormLifecycleGameTests.reload(h, fish);
                h.assertTrue(RareCoat.present(restored) == rare
                        && WildlifeJournal.form("brook_trout", restored).equals(expected),
                        "trout carrier mask " + mask + " roll " + roll);
            }
            for (int low : new int[]{7000, 1, 19002, 2003, 12004}) {
                var deer = RedDeerContent.RED_DEER.create(level, EntitySpawnReason.NATURAL);
                deer.snapTo(pos, 0, 0);
                deer.setUUID(new UUID(0x44454552, low));
                ShinyCharm.onSpawn(level, deer);
                int roll = low % 1000;
                boolean rare = roll == 0 || mask != 0 && roll < 4;
                var restored = FormLifecycleGameTests.reload(h, deer);
                h.assertTrue(RareCoat.present(restored) == rare
                        && WildlifeJournal.form("red_deer", restored).equals(rare ? "shiny" : "field_a"),
                        "deer carrier mask " + mask + " roll " + roll);
            }

            // Each narwhal would otherwise win the shoulder mark. A second charm never adds a residue.
            for (int low : new int[]{18000, 11001, 17002, 20003, 7004}) {
                var whale = org.realisticworldgen.fabric.PackIceLife.NARWHAL.create(level, EntitySpawnReason.NATURAL);
                whale.setUUID(new UUID(0x714752, low));
                whale.snapTo(pos);
                var resident = (org.realisticworldgen.fabric.Narwhal) FormLifecycleGameTests.reload(h, whale);
                ShinyCharm.onSpawn(level, resident);
                FormLifecycleGameTests.checkNarwhalCoat(h, resident, -1, false);
                ShinyCharm.onSpawn(level, whale);
                int roll = low % 1000;
                int expected = roll == 0 || mask != 0 && roll < 4 ? 15 : 9;
                FormLifecycleGameTests.checkNarwhalCoat(h, whale, expected, false);
                var saved = (org.realisticworldgen.fabric.Narwhal) FormLifecycleGameTests.reload(h, whale);
                saved.setUUID(new UUID(0x714752, expected == 15 ? 4 : 0));
                ShinyCharm.onSpawn(level, saved);
                FormLifecycleGameTests.checkNarwhalCoat(h, saved, expected, false);
            }

            // At each residue the adult would draw Pink feet and the calf would stay native.
            for (boolean calf : new boolean[]{false, true}) {
                int[] lows = calf ? new int[]{1000, 1, 2, 3, 4} : new int[]{0, 83001, 50002, 5003, 9004};
                for (int roll = 0; roll < lows.length; roll++) {
                    var hippo = HippoContent.HIPPO.create(level, EntitySpawnReason.NATURAL);
                    hippo.snapTo(pos, 0, 0);
                    hippo.setUUID(new UUID(0x48495050, lows[roll]));
                    hippo.setBaby(calf);
                    boolean rare = roll == 0 || mask != 0 && roll < 4;
                    int ordinary = calf ? 8 : 9;
                    h.assertTrue(ShinyCharm.roll(hippo.getUUID(), false) == roll
                            && ShinyCharm.freshFieldChoice(hippo.getUUID()) == ordinary,
                            "fixed hippo draw for mask " + mask + " roll " + roll);
                    ShinyCharm.onSpawn(level, hippo);
                    FormLifecycleGameTests.checkHippoCoat(h, hippo, rare ? 14 : ordinary);
                    var restored = (Hippo) FormLifecycleGameTests.reload(h, hippo);
                    restored.setAge(0);
                    restored.setUUID(new UUID(0x48495050, rare ? 4 : 0));
                    ShinyCharm.onSpawn(level, restored);
                    FormLifecycleGameTests.checkHippoCoat(h, restored, rare ? 14 : ordinary);
                }
            }

            // These tigers all win the ordinary draw. Only the existing rare decision may supersede it.
            for (int low : new int[]{18000, 11001, 17002, 20003, 7004}) {
                var tiger = TigerContent.TYPE.create(level, EntitySpawnReason.NATURAL);
                tiger.snapTo(pos, 0, 0);
                tiger.setUUID(new UUID(0x714752, low));
                ShinyCharm.onSpawn(level, tiger);
                int roll = low % 1000;
                boolean rare = roll == 0 || mask != 0 && roll < 4;
                var restored = FormLifecycleGameTests.reload(h, tiger);
                h.assertTrue(RareCoat.present(restored) == rare
                        && WildlifeJournal.form("tiger", restored).equals(rare ? "shiny" : "field_a"),
                        "tiger carrier mask " + mask + " roll " + roll);
            }
        }
        // Test the more distant carrier against the entire active roster.
        a.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        for (var row : WildlifeMorphs.forms().entrySet()) {
            String species = row.getKey();
            var animal = WildlifeJournalGameTests.specimen(h, species, new UUID(5501, 1002));
            animal.snapTo(pos, 0, 0);
            ShinyCharm.onSpawn(level, animal);
            boolean shiny = row.getValue().contains("shiny");
            String form = WildlifeJournal.form(species, animal);
            h.assertTrue(form.equals("shiny") == shiny && RareCoat.present(animal) == shiny, "pair " + species);
            h.assertTrue(java.util.Objects.equals(WildlifeMorphs.palette(species, form),
                    WildlifeMorphs.palette(animal)), "correct skin " + species);
            if (shiny && animal instanceof Bucketable catchable) {
                var bucket = catchable.getBucketItemStack();
                catchable.saveToBucketTag(bucket);
                var copy = animal.getType().create(level, EntitySpawnReason.BUCKET);
                copy.setUUID(new UUID(7860, 5));
                ((Bucketable) copy).loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
                h.assertTrue(RareCoat.present(copy) && WildlifeJournal.form(species, copy).equals("shiny"),
                        "a promoted " + species + " stays shiny on release");
            }
        }
        rescueAfterCombat(h, pos, b, charm);
        b.getInventory().setItem(3, ItemStack.EMPTY);
        a.setItemInHand(InteractionHand.OFF_HAND, charm.copy());
        b.setGameMode(GameType.SPECTATOR);
        h.assertTrue(b.isSpectator(), "second observer changes mode");
        a.snapTo(pos.add(0,-128,0), 0, 0);
        var edge = add(h, EntityTypes.FOX, pos, 8050, 3);
        h.assertTrue(RareCoat.present(edge), "carrier exactly 128 blocks away");
        edge.discard();
        a.snapTo(pos.add(0,-128.1,0), 0, 0);
        var distant = add(h, EntityTypes.FOX, pos, 8052, 2);
        h.assertFalse(RareCoat.present(distant), "outside 128 blocks");
        distant.discard();
        a.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        b.setItemInHand(InteractionHand.OFF_HAND, charm.copy());
        var far = add(h, EntityTypes.FOX, pos, 8051, 3);
        h.assertFalse(RareCoat.present(far), "spectator charm ignored");
        b.setGameMode(GameType.SURVIVAL);
        ShinyCharm.onSpawn(level, far);
        h.assertFalse(RareCoat.present(far), "spectator returning to survival cannot reroll");
        far.discard();
        a.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        b.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }

    private static void rescueAfterCombat(GameTestHelper h, Vec3 pos, ServerPlayer carrier, ItemStack charm) {
        var level = h.getLevel();
        for (int outcome = 0; outcome < 3; outcome++) {
            var horse = EntityTypes.SKELETON_HORSE.create(level, EntitySpawnReason.COMMAND);
            var skeleton = EntityTypes.SKELETON.create(level, EntitySpawnReason.COMMAND);
            horse.setUUID(new UUID(8100 + outcome, 1000 + outcome));
            horse.snapTo(pos, 0, 0);
            horse.setNoAi(true);
            horse.setTrap(true);
            h.assertTrue(level.addFreshEntity(horse), "trap enters world");
            for (boolean tamed : new boolean[]{false, true}) {
                horse.setTamed(tamed);
                horse.aiStep();
                h.assertTrue(WildlifeMorphs.species(horse) == null && WildlifeMorphs.palette(horse) == null
                        && !RareCoat.present(horse), "armed traps never qualify, even at roll zero");
            }
            horse.setTrap(false);
            horse.setTamed(false);
            horse.aiStep();
            h.assertTrue(WildlifeMorphs.species(horse) == null, "untamed horse");
            horse.setTamed(true);
            h.assertTrue(skeleton.startRiding(horse, true, false), "mount skeleton before next tick");
            horse.aiStep();
            h.assertTrue(WildlifeMorphs.species(horse) == null && WildlifeMorphs.species(skeleton) == null
                    && WildlifeMorphs.palette(horse) == null && !RareCoat.present(horse), "mounted ambush excluded");
            // Rescue restores the native entry even with a charm and a winning roll.
            carrier.getInventory().setItem(3, outcome == 2 ? ItemStack.EMPTY : charm.copy());
            skeleton.stopRiding();
            horse.aiStep();
            String key = "minecraft_skeleton_horse";
            h.assertTrue(key.equals(WildlifeMorphs.species(horse)) && !RareCoat.present(horse)
                    && WildlifeJournal.form(key, horse).equals("base") && WildlifeMorphs.palette(horse) == null, "rescued horse " + outcome);
            carrier.getInventory().setItem(3, charm.copy());
            h.assertTrue(skeleton.startRiding(horse, true, false), "remount");
            horse.aiStep();
            h.assertTrue(WildlifeMorphs.species(horse) == null, "remount hides the coat");
            skeleton.stopRiding();
            horse.aiStep();
            var restored = FormLifecycleGameTests.reload(h, horse);
            ShinyCharm.onSpawn(level, restored);
            h.assertTrue(key.equals(WildlifeMorphs.species(restored)) && !RareCoat.present(restored)
                    && WildlifeJournal.form(key, restored).equals("base"), "rescue result survives remount and reload");
            horse.discard();
            skeleton.discard();
        }
    }

    @GameTest
    public void golemFinishesStayThroughDamageShearingAndStatueDrops(GameTestHelper h) {
        var level = h.getLevel();
        var iron = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.COMMAND);
        iron.setUUID(new UUID(7990, 0));
        var intact = iron.getCrackiness();
        iron.setHealth(10);
        ShinyCharm.onSpawn(level, iron);
        var cracked = (net.minecraft.world.entity.animal.golem.IronGolem) FormLifecycleGameTests.reload(h, iron);
        h.assertTrue(intact != iron.getCrackiness() && cracked.getCrackiness() == iron.getCrackiness()
                && !RareCoat.present(cracked) && WildlifeMorphs.palette(cracked) == null, "native iron cracks survive reload");
        var snow = EntityTypes.SNOW_GOLEM.create(level, EntitySpawnReason.COMMAND);
        snow.setUUID(new UUID(7991, 0));
        for (boolean hat : new boolean[]{false, true}) {
            snow.setPumpkin(hat);
            ShinyCharm.onSpawn(level, snow);
            var saved = (net.minecraft.world.entity.animal.golem.SnowGolem) FormLifecycleGameTests.reload(h, snow);
            h.assertTrue(saved.hasPumpkin() == hat && !RareCoat.present(saved) && WildlifeMorphs.palette(saved) == null, "snow golem face retained");
        }
        var copper = EntityTypes.COPPER_GOLEM.create(level, EntitySpawnReason.COMMAND);
        copper.setCustomName(net.minecraft.network.chat.Component.literal("Penny"));
        copper.setUUID(new UUID(7992, 0));
        for (var stage : WeatheringCopper.WeatherState.values()) {
            copper.setWeatherState(stage);
            ShinyCharm.onSpawn(level, copper);
            var saved = (net.minecraft.world.entity.animal.golem.CopperGolem) FormLifecycleGameTests.reload(h, copper);
            h.assertTrue(saved.getWeatherState() == stage && !RareCoat.present(saved) && WildlifeMorphs.palette(saved) == null, "oxidation " + stage);
        }
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        Blocks.COPPER_GOLEM_STATUE.forEach(block -> {
            var state = block.defaultBlockState();
            var statue = new CopperGolemStatueBlockEntity(pos, state);
            statue.setLevel(level);
            statue.createStatue(copper);
            var drops = Block.getDrops(state, level, pos, statue, null, new ItemStack(Items.DIAMOND_PICKAXE));
            h.assertTrue(drops.size() == 1, "one statue " + block);
            var placed = new CopperGolemStatueBlockEntity(pos, state);
            placed.setLevel(level);
            placed.applyComponentsFromItemStack(drops.getFirst());
            var awake = placed.removeStatue(state);
            awake.setUUID(new UUID(7993, 1000));
            ShinyCharm.onSpawn(level, awake);
            h.assertTrue(!RareCoat.present(awake) && WildlifeMorphs.palette(awake) == null && copper.getCustomName().equals(awake.getCustomName()),
                    "moved statue keeps name and native finish " + block);
        });
        h.succeed();
    }

    @GameTest
    public void cageAndMetamorphosisKeepTheOriginalResult(GameTestHelper h) {
        var level = h.getLevel();
        var canary = CanaryContent.CANARY.create(level, EntitySpawnReason.COMMAND);
        canary.setUUID(new UUID(952, 1000));
        var cage = new ItemStack(CanaryContent.CAGED_CANARY);
        Bucketable.saveDefaultDataToBucketTag(canary, cage);
        var released = CanaryContent.CANARY.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        released.setUUID(new UUID(952, 1005));
        released.setMale(!canary.male());
        Bucketable.loadDefaultDataFromBucketTag(released, cage.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
        h.assertTrue(released.male() == canary.male()
                && WildlifeJournal.form("canary", canary).equals(WildlifeJournal.form("canary", released)),
                "cage retains sex and registered appearance");
        var pos = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 2)));
        var tadpole = add(h, EntityTypes.TADPOLE, pos, 8043, 0);
        var frog = tadpole.convertTo(EntityTypes.FROG, net.minecraft.world.entity.ConversionParams.single(tadpole,false,false), f -> {});
        h.assertTrue(frog != null && !RareCoat.present(frog) && ShinyCharm.coat(frog) == 0
                && WildlifeMorphs.palette(frog) == null, "metamorphosis never transfers a different species' slot");
        frog.discard();
        h.succeed();
    }

    @GameTest
    public void onlyFreshTreeNestOccupantsChooseBeforeRelease(GameTestHelper h) {
        var level = h.getLevel();
        var stem = h.absolutePos(new BlockPos(2, 1, 2));
        var positions = new java.util.ArrayList<BlockPos>();
        new BeehiveDecorator(1).place(new TreeDecorator.Context(level, (p, state) -> {
            level.setBlock(p, state, Block.UPDATE_CLIENTS);
            positions.add(p.immutable());
        }, RandomSource.create(314159), Set.of(stem, stem.above()), Set.of(stem.above(2)), Set.of()));
        h.assertTrue(positions.size() == 1, "tree nest placed");
        var pos = positions.getFirst();
        var hive = (BeehiveBlockEntity) level.getBlockEntity(pos);
        var rows = hive.collectComponents().get(DataComponents.BEES).bees();
        h.assertTrue(rows.size() == 2 || rows.size() == 3, "normal colony size");
        var key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
        boolean active = WildlifeMorphs.forms().get("minecraft_bee").contains("real_a");
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            var tag = row.entityData().copyTagWithoutId();
            var draw = new UUID(pos.asLong(), ((long) i << 32) | row.ticksInHive());
            int choice = ShinyCharm.fieldOrdinary("minecraft_bee", draw);
            int raw = tag.getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            h.assertTrue(raw == (active ? 4 + choice : -1), "decision stored before first release");
            var bee = (Bee) row.createEntity(level, pos);
            bee.setUUID(new UUID(0x7123, choice == 1 ? 11 : 9));
            ShinyCharm.onSpawn(level, bee);
            h.assertTrue(ShinyCharm.coat(bee) == choice, "replacement UUID ignored");
            h.assertTrue(ShinyCharm.treeBee(hive, row) == row, "never rewrite an existing decision");
        }
        h.assertTrue(Occupant.create(180).entityData().copyTagWithoutId().isEmpty(), "unrelated occupants untouched");
        h.succeed();
    }

    @GameTest
    public void hiveResidentsNeverDrawOnReplacementIdentities(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var winning = new UUID(0x7123, 9);
        String species = "minecraft_bee";
        for (boolean baby : new boolean[]{true, false}) {
            var fresh = EntityTypes.BEE.create(level, baby ? EntitySpawnReason.BREEDING : EntitySpawnReason.NATURAL);
            fresh.setBaby(baby);
            fresh.setUUID(new UUID(0xbee123, baby ? 10 : 22));
            fresh.snapTo(Vec3.atCenterOf(pos), 0, 0);
            h.assertTrue(ShinyCharm.fieldOrdinary(species, fresh.getUUID()) == (WildlifeMorphs.hasRoll(fresh) ? 1 : 0), "first slot");
            h.assertTrue(level.addFreshEntity(fresh), "admit new bee");
            try {
                boolean enabled = WildlifeMorphs.hasRoll(fresh);
                int expected = !enabled ? -1 : baby ? 4 : 5;
                h.assertTrue(beeDecision(fresh) == expected, "adult-only fresh roll");
                if (baby) {
                    h.assertTrue(!WildlifeMorphs.canRoll(fresh), "no adult draw at birth");
                    fresh.ageUp(1200, false);
                    h.assertTrue(!fresh.isBaby() && ShinyCharm.coat(fresh) == 0, "growth never adds a coat");
                }
                var loaded = (Bee) FormLifecycleGameTests.reload(h, fresh);
                h.assertTrue(beeDecision(loaded) == expected, "retain decision across entity reload");
            } finally {
                fresh.discard();
            }
        }

        String key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
        for (int raw : new int[]{-3, -2, -1, 0, 1, 2, 3, 4, 5}) {
            // -3 is the vanilla tree decorator's empty occupant, -2 grows up in the hive.
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putInt("Age", raw == -2 ? -50 : 0);
            tag.putBoolean("HasNectar", true);
            if (raw >= 0) {
                var data = new net.minecraft.nbt.CompoundTag();
                data.putByte(ShinyCharm.COAT_KEY, (byte) raw);
                tag.put(key, data);
            }
            var row = raw == -3 ? Occupant.create(600)
                    : new Occupant(TypedEntityData.of(EntityTypes.BEE, tag), 600, 600);
            for (int trip = 0; trip < 3; trip++) {
                var encoded = Occupant.CODEC.encodeStart(ops, row).getOrThrow();
                var saved = Occupant.CODEC.parse(ops, encoded).getOrThrow();
                var bee = (Bee) saved.createEntity(level, pos);
                h.assertTrue(bee != null && !bee.isBaby() && pos.equals(bee.getHivePos()), "restored adult");
                boolean enabled = WildlifeMorphs.hasRoll(bee);
                h.assertTrue(ShinyCharm.fieldOrdinary(species, winning) == (enabled ? 1 : 0), "replacement control");
                int expected = raw < 0 && enabled ? 4 : Math.max(-1, raw);
                h.assertTrue(beeDecision(bee) == expected, "decision before fresh admission " + raw);
                bee.setUUID(trip == 1 ? new UUID(0x7123, 11) : winning);
                bee.snapTo(Vec3.atCenterOf(pos), 0, 0);
                if (trip == 0 && raw != -3) h.assertTrue(bee.hasNectar(), "pollinated");
                bee.dropOffNectar();
                bee.setPersistentAngerEndTime(level.getGameTime() + 200);
                h.assertTrue(!bee.hasNectar() && beeDecision(bee) == expected, "nectar and anger preserve choice");
                ShinyCharm.onSpawn(level, bee);
                h.assertTrue(ShinyCharm.coat(bee) == (raw == 5 ? 1 : 0), "release result " + raw);
                String appearance = enabled && raw == 5 ? "real_a" : "base";
                h.assertTrue(appearance.equals(WildlifeJournal.form(species, bee)), "stable field entry");
                row = Occupant.of(bee);
                h.assertTrue(!row.entityData().contains("UUID") && beeDecision(bee) == expected,
                        "UUID stripped, decision retained on trip " + trip);
                h.assertTrue(row.entityData().copyTagWithoutId().getCompoundOrEmpty(key)
                        .getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == expected, "hive stores decision");
            }
        }
        h.succeed();
    }

    private static int beeDecision(Bee bee) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, bee.registryAccess());
        var key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
        if (!bee.save(output)) throw new AssertionError("bee save");
        return output.buildResult().getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
    }
}
