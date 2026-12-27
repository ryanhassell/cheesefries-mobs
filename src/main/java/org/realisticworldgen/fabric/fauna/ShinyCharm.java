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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** A single choice at insertion or rescue. Equipment changes, views and reloads cannot reroll it. */
public final class ShinyCharm {
    private ShinyCharm() {}
    static final int RANGE = 128;
    static final byte SHINY = 3;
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
            if (WildlifeMorphs.eligible(before) && WildlifeMorphs.eligible(after)) remember(after, coat(before));
        });
    }

    private static Byte stored(Entity entity) {
        return saved == null ? null : ((AttachmentTarget) entity).getAttached(saved);
    }

    static byte coat(Entity entity) {
        return coat(entity, WildlifeMorphs.legacyRoll(entity));
    }

    static byte coat(Entity entity, boolean legacy) {
        var value = stored(entity);
        return value != null && value >= 0 && value <= SHINY ? value : natural(entity.getUUID(), legacy);
    }

    private static void remember(Entity entity, byte choice) {
        if (saved != null && choice >= 0 && choice <= SHINY) ((AttachmentTarget) entity).setAttached(saved, choice);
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
        if (stored(animal) == null) remember(animal, coat(animal));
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
        var components = statue.components();
        var data = components.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .update(tag -> tag.putByte(STORED_COAT, coat(golem)));
        statue.setComponents(DataComponentMap.builder().addAll(components).set(DataComponents.CUSTOM_DATA, data).build());
    }

    public static void restoreStatue(CopperGolemStatueBlockEntity statue, CopperGolem golem) {
        var data = statue.components().get(DataComponents.CUSTOM_DATA);
        if (data != null && golem != null) remember(golem, data.copyTag().getByteOr(STORED_COAT, (byte) -1));
    }

    static boolean bonusCandidate(long roll) {
        return roll > 0 && roll < 4;
    }

    public static void onSpawn(ServerLevel level, Entity animal) {
        // UUID alone handles 997 of 1,000 spawns. The other three remember even a miss.
        if (saved == null || !WildlifeMorphs.eligible(animal)
                || !bonusCandidate(roll(animal.getUUID(), WildlifeMorphs.legacyRoll(animal)))
                || stored(animal) != null) return;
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
        if (saved == null || !WildlifeMorphs.eligible(mob)) return;
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> {
            tag.putByte(STORED_COAT, coat(mob));
            if (mob instanceof Canary bird) tag.putBoolean("CanaryMale", bird.male());
        });
    }

    public static void loadBucket(Mob mob, CompoundTag tag) {
        if (saved == null || !WildlifeMorphs.eligible(mob)) return;
        remember(mob, tag.getByteOr(STORED_COAT, (byte) -1));
        if (mob instanceof Canary bird) bird.setMale(tag.getBooleanOr("CanaryMale", bird.male()));
    }
}
