package org.realisticworldgen.fabric.fauna;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TypedEntityData;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** A single choice at insertion or rescue. Equipment changes, views and reloads cannot reroll it. */
public final class ShinyCharm {
    private ShinyCharm() {}
    static final int RANGE = 128;
    static final byte SHINY = 3;
    // 0..3 on a Minecraft entity were the retired blanket coats. The original
    // field rolls use 4..7, including 4 for a deliberate native result.
    private static final byte FIELD = 4;
    // A saved miss and a hit on fresh-only field slots live outside both historical
    // 0..3 and Minecraft's 4..7. Neither is a possible UUID fallback.
    static final byte FRESH_BASE = 8, FRESH_FIELD_A = 9;
    // Byte 6 already decoded as slot B, but no prior horse had an active B.
    // Never make that old value visible when enabling the new brown marking.
    private static final byte HORSE_ROAN = 10;
    static final String COAT_KEY = "realistic_worldgen:wildlife_coat";
    private static final String STORED_COAT = "realistic_worldgen:coat";
    private static AttachmentType<Byte> saved;
    private static AttachmentType<Boolean> rescued;
    private static Item charm;

    public static void register() {
        var id = Identifier.fromNamespaceAndPath("realistic_worldgen", "shiny_charm");
        if (charm != null) return;
        var properties = new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id))
                .stacksTo(1).rarity(Rarity.EPIC).component(DataComponents.LORE, new ItemLore(List.of(
                        Component.translatable("item.realistic_worldgen.shiny_charm.bonus"),
                        Component.translatable("item.realistic_worldgen.shiny_charm.limit"))));
        charm = Registry.register(BuiltInRegistries.ITEM, id, new Item(properties));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> tab.accept(charm));
    }

    public static void install() {
        WildlifeMorphs.indexTypes();
        saved = AttachmentRegistry.create(Identifier.parse(COAT_KEY),
                builder -> builder.persistent(Codec.BYTE).syncWith(ByteBufCodecs.BYTE, AttachmentSyncPredicate.all()));
        rescued = AttachmentRegistry.create(Identifier.parse("realistic_worldgen:rescued_horse"),
                builder -> builder.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));
        ShoulderCoats.install();
        // Vanilla statue loot only includes the name. Retain the finish when
        // mining and moving a statue, including weathered and waxed blocks.
        var statues = new HashSet<ResourceKey<LootTable>>();
        Blocks.COPPER_GOLEM_STATUE.forEach(block -> block.getLootTable().ifPresent(statues::add));
        LootTableEvents.MODIFY.register((key, builder, source, registries) -> {
            if (statues.contains(key) && source.isBuiltin()) {
                builder.apply(CopyComponentsFunction.copyComponentsFromBlockEntity(LootContextParams.BLOCK_ENTITY)
                        .include(DataComponents.CUSTOM_DATA));
            }
        });
        // A hive, lodge or shoulder can drop the UUID. Preserve the actual result in the
        // entity data even for legacy residents that have never benefited from a charm.
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            // Fresh tame mounts have already rolled. Legacy tame mounts keep their
            // natural result. An armed trap has no result until after the fight.
            if (entity instanceof SkeletonHorse horse && rescued(horse)) {
                preserve(horse);
                ((AttachmentTarget) horse).setAttached(rescued, true);
            }
            var type = entity.getType();
            if (type == EntityTypes.BEE || type == EntityTypes.PARROT
                    || entity instanceof org.realisticworldgen.fabric.Beaver
                    || entity instanceof org.realisticworldgen.fabric.RiverOtter) {
                preserve(entity);
            }
        });
        // A tadpole becoming a frog, or a sheared mooshroom, remains the same individual.
        ServerLivingEntityEvents.MOB_CONVERSION.register((before, after, params) -> {
            if (WildlifeMorphs.hasRoll(after)) {
                // Changing species never transfers a slot to an unrelated appearance.
                byte result = before.getType() == after.getType() ? coat(before) : 0;
                remember(after, result);
            }
        });
    }

    public interface HorseHistory {
        boolean cheesefries$restoredHorse();
    }

    private static boolean restoredHorse(Entity animal) {
        return animal.getType() == EntityTypes.HORSE
                && (!(animal instanceof HorseHistory history) || history.cheesefries$restoredHorse());
    }

    private static Byte stored(Entity entity) {
        return saved == null ? null : ((AttachmentTarget) entity).getAttached(saved);
    }

    private static boolean freshField(Entity entity) {
        return entity instanceof DwarfChameleon || entity instanceof Tiger
                || (entity instanceof RedPanda || entity instanceof Seahorse
                    || entity instanceof GardenEel || entity instanceof Sunfish) && WildlifeMorphs.hasRoll(entity);
    }

    static byte coat(Entity entity) {
        return coat(entity, WildlifeMorphs.legacySlots(entity));
    }

    static byte coat(Entity entity, boolean legacy) {
        var value = stored(entity);
        if (WildlifeMorphs.minecraft(entity)) return atAge(entity, fieldResult(value, entity.getType() == EntityTypes.HORSE));
        if (value != null && freshField(entity)) {
            if (value == FRESH_BASE) return 0;
            if (value == FRESH_FIELD_A) return FRESH_FIELD_A;
        }
        return value != null && value >= 0 && value <= SHINY ? value : natural(entity.getUUID(), legacy);
    }

    // Calves retain the existing rare draw. An ordinary win instead records a native
    // miss at birth, so growing up cannot reveal a marking that was never visible.
    private static byte atAge(Entity animal, byte choice) {
        if (choice == 1 && (animal.getType() == EntityTypes.CAMEL || animal.getType() == EntityTypes.DOLPHIN)
                && animal instanceof net.minecraft.world.entity.AgeableMob young && young.isBaby()) return 0;
        return choice;
    }

    static byte fieldResult(Byte stored) {
        return stored != null && stored >= FIELD && stored <= FIELD + SHINY ? (byte) (stored - FIELD) : 0;
    }

    static byte fieldResult(Byte value, boolean horse) {
        if (horse && value != null) {
            if (value == HORSE_ROAN) return 2;
            if (value == FIELD + 2) return 0;
        }
        return fieldResult(value);
    }

    static byte encodedField(byte choice, boolean horse) {
        return horse && choice == 2 ? HORSE_ROAN : (byte) (FIELD + choice);
    }

    private static byte encoded(Entity entity, byte choice) {
        return WildlifeMorphs.minecraft(entity) ? encodedField(choice, entity.getType() == EntityTypes.HORSE) : choice;
    }

    private static void remember(Entity entity, byte choice) {
        if (saved != null && (choice >= 0 && choice <= SHINY
                || freshField(entity) && (choice == FRESH_BASE || choice == FRESH_FIELD_A))) {
            ((AttachmentTarget) entity).setAttached(saved, encoded(entity, choice));
        }
    }

    // Never reinterpret an already-shipped shiny. New species mix in an independent
    // UUID word: bit zero of the low word also chooses sex or markings in several mobs.
    static long roll(UUID id, boolean legacy) {
        if (legacy) return RareCoat.roll(id);
        return ((id.getLeastSignificantBits() & 0x3fff_ffff_ffff_ffffL)
                ^ (id.getMostSignificantBits() >>> 32)) % RareCoat.ODDS;
    }

    static byte natural(UUID id, boolean legacy) {
        return roll(id, legacy) == 0 ? SHINY : ExtraCoats.ordinary(id);
    }

    public static void preserve(Entity animal) {
        if (WildlifeMorphs.hasRoll(animal) && stored(animal) == null) remember(animal, coat(animal));
    }

    static boolean rescued(SkeletonHorse horse) {
        if (!horse.isTamed() || !horse.isAlive() || horse.isTrap()) return false;
        if (horse.isVehicle() && horse.hasPassenger(ShinyCharm::hostile)) return false;
        // Vanilla only sends the tame bit, not the armed trap bit.
        return !horse.level().isClientSide()
                || rescued != null && Boolean.TRUE.equals(((AttachmentTarget) horse).getAttached(rescued));
    }

    private static boolean hostile(Entity rider) {
        return rider instanceof Enemy || rider instanceof Rabbit rabbit && rabbit.getVariant() == Rabbit.Variant.EVIL
                || rider.getType().getCategory() == MobCategory.MONSTER && rider.getType() != EntityTypes.SULFUR_CUBE
                || rider.isVehicle() && rider.hasPassenger(ShinyCharm::hostile);
    }

    // The trap goal tames the original horse *before* seating its skeleton. Wait
    // until both changes are visible. Only an eligibility transition can roll.
    public static void updateHorse(SkeletonHorse horse) {
        if (rescued == null || !(horse.level() instanceof ServerLevel level)) return;
        var attachments = (AttachmentTarget) horse;
        boolean free = rescued(horse);
        if (free == Boolean.TRUE.equals(attachments.getAttached(rescued))) return;
        if (free && stored(horse) == null) {
            onSpawn(level, horse);
            preserve(horse);
        }
        attachments.setAttached(rescued, free);
    }

    // Statues build a new golem on awakening. Carry just the finish alongside
    // the name in the components that travel with both the block and its item.
    public static void saveStatue(CopperGolemStatueBlockEntity statue, CopperGolem golem) {
        if (!WildlifeMorphs.hasRoll(golem)) return;
        var components = statue.components();
        var data = components.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .update(tag -> tag.putByte(STORED_COAT, encoded(golem, coat(golem))));
        statue.setComponents(DataComponentMap.builder().addAll(components).set(DataComponents.CUSTOM_DATA, data).build());
    }

    public static void restoreStatue(CopperGolemStatueBlockEntity statue, CopperGolem golem) {
        var data = statue.components().get(DataComponents.CUSTOM_DATA);
        if (golem != null && WildlifeMorphs.hasRoll(golem)) {
            remember(golem, data == null ? 0 : fieldResult(data.copyTag().getByteOr(STORED_COAT, (byte) -1)));
        }
    }

    static boolean bonusCandidate(long roll) {
        return roll > 0 && roll < 4;
    }

    // A common field coat uses a different draw from rarity. Each enabled slot
    // gets one of sixteen outcomes. Missing slots leave the original appearance.
    private static int fieldDraw(UUID id) {
        return (int) (mix(id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 23)) & 15);
    }

    static byte freshFieldChoice(UUID id) {
        return fieldDraw(id) == 0 ? FRESH_FIELD_A : FRESH_BASE;
    }

    static byte fieldOrdinary(String species, UUID id) {
        int draw = fieldDraw(id);
        if (draw > 1) return 0;
        byte choice = (byte) (1 + draw);
        return WildlifeMorphs.rolledForm(species, choice).equals("base") ? 0 : choice;
    }

    // Called only around the finalized pack member in NaturalSpawner's chunk generation loop.
    // The synced attachment setter calls PlayerLookup.tracking even before a mob is tracked.
    // Decide here without a charm, then persist directly in the one new, worker-owned record.
    public static void insertGenerated(ServerLevelAccessor level, Entity animal, Runnable insert) {
        if (level instanceof WorldGenRegion region && saved != null && WildlifeMorphs.minecraft(animal)
                && WildlifeMorphs.hasRoll(animal) && stored(animal) == null && !restoredHorse(animal)
                && WildlifeMorphs.canRoll(animal)
                && region.getCenter().equals(animal.chunkPosition())
                && region.getChunk(region.getCenter().x(), region.getCenter().z()) instanceof ProtoChunk chunk
                && !(chunk instanceof ImposterProtoChunk)) {
            appendGenerated(chunk.getEntities(), animal.getUUID(), encoded(animal, generatedChoice(animal)), insert);
            return;
        }
        insert.run();
    }

    static byte generatedChoice(Entity animal) {
        return atAge(animal, generatedChoice(WildlifeMorphs.species(animal), animal.getUUID(), WildlifeMorphs.eligible(animal)));
    }

    static byte generatedChoice(String species, UUID id, boolean rareEnabled) {
        return rareEnabled && roll(id, false) == 0 ? SHINY : fieldOrdinary(species, id);
    }

    // At tree placement the new adult has no UUID. Use the existing timer, position and
    // slot as the draw key without advancing the decorator's random stream. Save misses too.
    public static Occupant treeBee(BeehiveBlockEntity nest, Occupant bee) {
        int slot = nest.getOccupantCount();
        int rest = BeehiveBlockEntity.MIN_OCCUPATION_TICKS_NECTARLESS;
        if (saved == null || !nest.getBlockState().is(Blocks.BEE_NEST) || nest.isRemoved()
                || slot >= BeehiveBlockEntity.MAX_OCCUPANTS
                || bee.entityData().type() != EntityTypes.BEE || bee.minTicksInHive() != rest
                || bee.ticksInHive() < 0 || bee.ticksInHive() >= rest - 1
                || WildlifeMorphs.skinPalette("minecraft_bee", "real_a") == null) return bee;
        var tag = bee.entityData().copyTagWithoutId();
        if (!tag.isEmpty()) return bee;
        var draw = new UUID(nest.getBlockPos().asLong(), ((long) slot << 32) | bee.ticksInHive());
        var data = new CompoundTag();
        data.putByte(COAT_KEY, (byte) (FIELD + fieldOrdinary("minecraft_bee", draw)));
        tag.put(AttachmentTarget.NBT_ATTACHMENT_KEY, data);
        return new Occupant(TypedEntityData.of(EntityTypes.BEE, tag), bee.ticksInHive(), bee.minTicksInHive());
    }

    static void appendGenerated(List<CompoundTag> records, UUID id, byte encodedCoat, Runnable insert) {
        int index = records.size();
        insert.run();
        // Never search existing records or guess if an insertion was cancelled or replaced.
        if (records.size() != index + 1) return;
        CompoundTag row = records.get(index);
        if (!id.equals(row.read("UUID", UUIDUtil.CODEC).orElse(null))) return;
        String key = AttachmentTarget.NBT_ATTACHMENT_KEY;
        CompoundTag data = row.getCompound(key).orElse(null);
        if (data == null) {
            if (row.contains(key)) return;
            data = new CompoundTag();
            row.put(key, data);
        }
        if (!data.contains(COAT_KEY)) data.putByte(COAT_KEY, encodedCoat);
    }

    public static void onSpawn(ServerLevel level, Entity animal) {
        if (saved == null || !WildlifeMorphs.hasRoll(animal) || stored(animal) != null || restoredHorse(animal)) return;
        boolean freshOnly = freshField(animal);
        if (freshOnly) {
            boolean fresh = animal instanceof DwarfChameleon c ? c.claimFreshCoat()
                    : animal instanceof Tiger tiger ? tiger.claimFreshCoat()
                    : animal instanceof GardenEel eel ? eel.claimFreshCoat()
                    : animal instanceof Seahorse fish ? fish.claimFreshCoat()
                    : animal instanceof Sunfish sunfish ? sunfish.claimFreshCoat()
                    : ((RedPanda) animal).claimFreshCoat();
            if (!fresh) return;
        }
        if (freshOnly || WildlifeMorphs.minecraft(animal)) {
            if (!WildlifeMorphs.canRoll(animal)) return;
            long roll = roll(animal.getUUID(), false);
            boolean rare = WildlifeMorphs.eligible(animal)
                    && (roll == 0 || bonusCandidate(roll) && carrier(level, animal) != null);
            // Keep natural and charm-promoted jungle tigers ahead of the independent field draw.
            if (rare) remember(animal, SHINY);
            else remember(animal, freshOnly ? freshFieldChoice(animal.getUUID())
                    : atAge(animal, fieldOrdinary(WildlifeMorphs.species(animal), animal.getUUID())));
            return;
        }
        // Most of our own creatures can keep their established deterministic UUID roll.
        if (!WildlifeMorphs.eligible(animal)
                || !bonusCandidate(roll(animal.getUUID(), WildlifeMorphs.legacyRoll(animal)))) return;
        remember(animal, carrier(level, animal) != null ? SHINY : ExtraCoats.ordinary(animal.getUUID()));
    }

    // Rank only carriers. An uncharmed companion cannot dilute the bonus. Once a carrier
    // is known, skip even the inventory check for players who cannot outrank them.
    static ServerPlayer carrier(ServerLevel level, Entity animal) {
        ServerPlayer winner = null;
        for (var player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.distanceToSqr(animal) > RANGE * RANGE) continue;
            if (winner != null && !preferred(animal.getUUID(), player.getUUID(), winner.getUUID())) continue;
            if (carries(player)) winner = player;
        }
        return winner;
    }

    // Rendezvous hashing gives each eligible carrier one equal chance regardless of
    // iteration order, distance within the radius, or extra copies of the charm.
    static boolean preferred(UUID animal, UUID candidate, UUID incumbent) {
        int compare = Long.compareUnsigned(score(animal, candidate), score(animal, incumbent));
        return compare > 0 || compare == 0 && candidate.compareTo(incumbent) < 0;
    }

    private static long score(UUID animal, UUID player) {
        return mix(animal.getMostSignificantBits() ^ Long.rotateLeft(animal.getLeastSignificantBits(), 19)
                ^ mix(player.getMostSignificantBits()) ^ Long.rotateLeft(mix(player.getLeastSignificantBits()), 33));
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }

    static boolean carries(ServerPlayer player) {
        if (player.getOffhandItem().is(charm)) return true;
        for (var stack : player.getInventory().getNonEquipmentItems()) if (stack.is(charm)) return true;
        return false;
    }

    public static void saveBucket(Mob mob, ItemStack stack) {
        if (saved == null || (!WildlifeMorphs.hasRoll(mob) && !(mob instanceof Canary))) return;
        if (mob instanceof Seahorse) {
            // Preserve the actual hit OR miss. Never manufacture a legacy UUID coat on capture.
            Byte choice = stored(mob);
            if (choice != null && (choice == FRESH_BASE || choice == FRESH_FIELD_A) && WildlifeMorphs.canRoll(mob))
                CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> tag.putByte(STORED_COAT, choice));
            return;
        }
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> {
            if (WildlifeMorphs.hasRoll(mob)) tag.putByte(STORED_COAT, encoded(mob, coat(mob)));
            if (mob instanceof Canary bird) tag.putBoolean("CanaryMale", bird.male());
        });
    }

    public static void loadBucket(Mob mob, CompoundTag tag) {
        if (saved != null && WildlifeMorphs.hasRoll(mob)) {
            byte value = tag.getByteOr(STORED_COAT, (byte) -1);
            // The common hook precedes Seahorse.setVariant. Inspect the saved host, not constructor yellow.
            if (mob instanceof Seahorse) {
                if (tag.getIntOr("Variant", -1) == SeahorseRules.Variant.YELLOW.ordinal()
                        && (value == FRESH_BASE || value == FRESH_FIELD_A)) remember(mob, value);
                return;
            }
            remember(mob, WildlifeMorphs.minecraft(mob) ? fieldResult(value) : value);
        }
        if (mob instanceof Canary bird) bird.setMale(tag.getBooleanOr("CanaryMale", bird.male()));
    }
}
