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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TypedEntityData;
import org.realisticworldgen.fabric.Crab;
import org.realisticworldgen.fabric.MuskOx;
import org.realisticworldgen.fabric.Narwhal;
import org.realisticworldgen.fabric.Walrus;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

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
    // Both species once used 3 for a retired skin. Neither that byte nor an old
    // UUID may reveal a new rare. Each rare has its own persistent wire value.
    private static final byte FRECKLED_HIPPO = 14, TWO_TUSKS = 15;
    static byte hippoCoat(Byte value) {
        return freshRareCoat(value, FRECKLED_HIPPO);
    }

    static byte narwhalCoat(Byte value) {
        return freshRareCoat(value, TWO_TUSKS);
    }

    private static byte freshRareCoat(Byte value, byte rare) {
        if (value == null) return 0;
        if (value == rare) return SHINY;
        return value == FRESH_FIELD_A ? FRESH_FIELD_A : 0;
    }

    // The old starfish byte 3 represented an unrelated skin. A transient sprite
    // gets seven arms only from an explicit award after its native colour settles.
    private static final byte SEVEN_ARMS = 16;
    static byte starfishCoat(Byte value) {
        return value != null && value == SEVEN_ARMS ? SHINY : 0;
    }

    private static final byte PAIRED_EXTRA_TUSKS = 17, UNSPOTTED = 18;
    static byte walrusCoat(Byte value) {
        return value != null && value == PAIRED_EXTRA_TUSKS ? SHINY : 0;
    }

    static byte giraffeCoat(Byte value, UUID id) {
        if (value != null && value == UNSPOTTED) return SHINY;
        // Old slot 1 still means netted lower legs. Unknown bytes and absent data
        // used the original UUID calculation, whose retired 3 displayed the base.
        byte old = value != null && value >= 0 && value <= SHINY ? value : natural(id, false);
        return old == 1 ? (byte) 1 : 0;
    }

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
        BucketFishSize.install();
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

    /** A restored UUID-only animal keeps its historical appearance even if someone reinserts it. */
    public interface LocalHost {
        boolean restoredLocalCoat();
    }

    public interface HorseHistory {
        boolean cheesefries$restoredHorse();
    }

    private static boolean restoredMount(Entity animal) {
        return wire(animal) != FieldWire.STANDARD
                && (!(animal instanceof HorseHistory history) || history.cheesefries$restoredHorse());
    }

    private static Byte stored(Entity entity) {
        return saved == null ? null : ((AttachmentTarget) entity).getAttached(saved);
    }

    /** A constructor-created animal may consume one ordinary draw. Loading saved data closes it. */
    public interface FreshFieldHost {
        boolean claimFreshCoat();
    }

    // Barn and snowy owls share their Java class. Only the snowy owl uses a
    // new persistent field draw. Barn owls store only a local change to their original UUID result.
    private static boolean freshFieldHost(Entity entity) {
        return entity instanceof FreshFieldHost && (!(entity instanceof HuntingOwl owl) || owl.snowy());
    }

    private static boolean freshField(Entity entity) {
        return entity instanceof DwarfChameleon || entity instanceof Tiger
                || (freshFieldHost(entity) || entity instanceof RedPanda || entity instanceof Seahorse
                    || entity instanceof GardenEel || entity instanceof Sunfish || entity instanceof Gharial)
                    && WildlifeMorphs.hasRoll(entity);
    }

    static byte coat(Entity entity) {
        return coat(entity, WildlifeMorphs.legacySlots(entity));
    }

    static byte coat(Entity entity, boolean legacy) {
        var value = stored(entity);
        if (entity instanceof Hippo) return hippoCoat(value);
        if (entity instanceof Narwhal) return narwhalCoat(value);
        if (entity instanceof Starfish) return starfishCoat(value);
        if (entity instanceof Walrus) return walrusCoat(value);
        if (entity instanceof Giraffe) return giraffeCoat(value, entity.getUUID());
        if (entity instanceof TropicalFish) return Clownfish.host(entity) ? Clownfish.decode(value) : 0;
        if (WildlifeMorphs.minecraft(entity)) return atAge(entity, wire(entity).decode(value));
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

    // Byte 6 belongs to the original second slots, including domestic llama.
    // Later B additions must never activate an old 6 or each other's saved byte.
    enum FieldWire {
        STANDARD(6), HORSE(10), TRADER(11);

        private final byte second;

        FieldWire(int second) {
            this.second = (byte) second;
        }

        byte decode(Byte value) {
            if (value == null) return 0;
            if (value == second) return 2;
            if (value == FIELD + 2 || (this == TRADER && value == FIELD + SHINY)) return 0;
            return fieldResult(value);
        }

        byte encode(byte choice) {
            return choice == 2 ? second : (byte) (FIELD + choice);
        }
    }

    private static FieldWire wire(Entity animal) {
        if (animal.getType() == EntityTypes.HORSE) return FieldWire.HORSE;
        if (animal.getType() == EntityTypes.TRADER_LLAMA) return FieldWire.TRADER;
        return FieldWire.STANDARD;
    }

    private static byte encoded(Entity entity, byte choice) {
        if (entity instanceof Hippo && choice == SHINY) return FRECKLED_HIPPO;
        if (entity instanceof Narwhal && choice == SHINY) return TWO_TUSKS;
        if (entity instanceof Starfish && choice == SHINY) return SEVEN_ARMS;
        if (entity instanceof Walrus && choice == SHINY) return PAIRED_EXTRA_TUSKS;
        if (entity instanceof Giraffe && choice == SHINY) return UNSPOTTED;
        return WildlifeMorphs.minecraft(entity) ? wire(entity).encode(choice) : choice;
    }

    private static void remember(Entity entity, byte choice) {
        // A generic conversion or preservation must never mint a tropical fish decision.
        if (entity instanceof TropicalFish) return;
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
    private static int fieldBits(UUID id) {
        return (int) mix(id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 23));
    }

    private static int fieldDraw(UUID id) {
        return fieldBits(id) & 15;
    }

    // Only formerly unmarked zebras enter the new draw. Leave the entire charm
    // window to the legacy path, including in proto chunks without player access.
    static boolean zebraFieldCandidate(UUID id) {
        long draw = RareCoat.roll(id);
        return draw != 0 && !bonusCandidate(draw) && ExtraCoats.ordinary(id) != 1;
    }

    // The existing natural and charm draws must still use the old path, including
    // generated packs where a nearby charm cannot be checked until admission.
    static boolean standardFieldCandidate(UUID id) {
        long draw = roll(id, false);
        return draw != 0 && !bonusCandidate(draw);
    }

    // Keep the wolf's low-word rare and charm draws on their old path, including proto chunks.
    static boolean manedWolfFieldCandidate(UUID id) {
        long draw = RareCoat.roll(id);
        return draw != 0 && !bonusCandidate(draw);
    }

    private static boolean admitsField(Entity animal) {
        if (animal instanceof ManedWolf) return manedWolfFieldCandidate(animal.getUUID());
        if (animal instanceof Catfish fish)
            return CatfishRules.normalScale(fish.scale()) && standardFieldCandidate(animal.getUUID());
        if (animal instanceof Sable || animal instanceof BrookTrout || animal instanceof ReefShark)
            return standardFieldCandidate(animal.getUUID());
        return !(animal instanceof PlainsZebra) || zebraFieldCandidate(animal.getUUID());
    }

    static byte freshFieldChoice(UUID id) {
        return fieldDraw(id) == 0 ? FRESH_FIELD_A : FRESH_BASE;
    }

    // Only five native slots can gain a white face. Keep the reserved residues
    // untouched, including zero, which a musk ox still displays as base.
    static boolean muskOxCandidate(UUID id) {
        return Integer.remainderUnsigned(id.hashCode(), 100) < 5 && standardFieldCandidate(id);
    }

    static boolean whiteFace(MuskOx ox, PlanetModel planet) {
        return ox.claimFreshCoat() && muskOxCandidate(ox.getUUID())
                && BirthHabitat.northernTundra(planet, ox.blockPosition());
    }

    // Both are ordinary coats. One draw in sixteen keeps the less local coat.
    static byte stoatChoice(UUID id, boolean snow) {
        boolean exception = fieldDraw(id) == 0;
        return snow != exception ? FRESH_BASE : FRESH_FIELD_A;
    }

    // The original mottled slot always wins. Only one extra plain slot needs
    // the pool check, once, before storing the same two existing attachment values.
    static byte crabChoice(UUID id, ServerLevelAccessor world, ChunkAccess generated, BlockPos pos) {
        int draw = fieldDraw(id);
        if (draw == 0) return FRESH_FIELD_A;
        if (draw != 1) return FRESH_BASE;
        return BirthHabitat.rockPool(world instanceof ServerLevel level ? level : null,
                generated, pos, world.getSeaLevel()) ? FRESH_FIELD_A : FRESH_BASE;
    }

    // zebraFieldCandidate already reserved Shadow stripes and all four legacy rare outcomes.
    // Keep the fork at draw zero. Only one previously plain draw needs the birth column.
    static byte zebraChoice(UUID id, BooleanSupplier southernSavanna) {
        int draw = fieldDraw(id);
        if (draw == 0) return FRESH_FIELD_A;
        if (draw == 1 && southernSavanna.getAsBoolean()) return 1;
        return FRESH_BASE;
    }

    // Keep both halves of the original marking slot. Only half of the next
    // plain slot can gain the marking, outside the reserved natural and charm draws.
    static byte regionalFieldChoice(UUID id, BooleanSupplier habitat) {
        int bits = fieldBits(id);
        if ((bits & 15) == 0) return FRESH_FIELD_A;
        return (bits & 31) == 1 && standardFieldCandidate(id) && habitat.getAsBoolean()
                ? FRESH_FIELD_A : FRESH_BASE;
    }

    static byte bluegillChoice(UUID id, EntitySpawnReason reason, BooleanSupplier pond) {
        return reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION
                ? regionalFieldChoice(id, pond) : freshFieldChoice(id);
    }

    private static byte freshFieldChoice(Entity animal, ServerLevelAccessor world, ChunkAccess generated) {
        // Live admission already tested the rare and charm. On the generation
        // worker the same natural draw belongs solely to the new proto record.
        if (animal instanceof Walrus || animal instanceof Giraffe)
            return generatedChoice(WildlifeMorphs.species(animal), animal.getUUID(), generated != null);
        if (animal instanceof Bluegill fish) return bluegillChoice(fish.getUUID(), fish.finOrigin(),
                () -> BirthHabitat.coppernosePond(fish, world, generated));
        if (animal instanceof BurrowingOwl owl) return regionalFieldChoice(owl.getUUID(),
                () -> BirthHabitat.owlPrairie(owl, world, generated));
        if (animal instanceof PlainsZebra) return zebraChoice(animal.getUUID(),
                () -> BirthHabitat.southernSavanna(MobSpawns.planet(world), animal.blockPosition()));
        if (animal instanceof Crab) return crabChoice(animal.getUUID(), world, generated, animal.blockPosition());
        if (animal instanceof CaveColony colony) return freshFieldChoice(colony.oilbirdCoatKey());
        if (animal instanceof Stoat) {
            boolean snow = BirthHabitat.snowy(world instanceof ServerLevel level ? level : null,
                    generated, animal.blockPosition(), world.getSeaLevel());
            return stoatChoice(animal.getUUID(), snow);
        }
        return generatedFieldChoice(animal.getUUID(), generated != null
                && (animal instanceof RedDeer || animal instanceof Hippo || animal instanceof Narwhal));
    }

    static byte dwarfChoice(UUID id, boolean fynbos) {
        return fynbos && fieldDraw(id) == 1 ? FRESH_FIELD_A : freshFieldChoice(id);
    }

    // Only the first, server-side choice reads the habitat. World generation supplies
    // the new chunk directly and never queries players or loads chunks from the live level.
    static byte localChoice(Entity animal, ServerLevel level, ChunkAccess generated) {
        UUID id = animal.getUUID();
        if (WildlifeMorphs.eligible(animal)) {
            long draw = roll(id, WildlifeMorphs.legacyRoll(animal));
            if (draw == 0 || level != null && bonusCandidate(draw) && carrier(level, animal) != null) return SHINY;
        }
        if (!needsHabitat(id)) return ExtraCoats.ordinary(id);
        return BirthHabitat.sample(animal, level, generated).ordinary(id);
    }

    // Only buckets 0..14 differ from NONE under any current bias. Check after rarity
    // and the charm, before even fetching a chunk or probing up to 25 canopy columns.
    static boolean needsHabitat(UUID id) {
        return Integer.remainderUnsigned(id.hashCode(), 100) < 15;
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
        // These new field coats have no UUID fallback after the proto record is loaded.
        boolean fieldHost = (freshFieldHost(animal) && admitsField(animal)) || animal instanceof Gharial;
        boolean barn = animal instanceof HuntingOwl owl && !owl.snowy();
        if (level instanceof WorldGenRegion region && saved != null && !(animal instanceof TropicalFish)
                && (WildlifeMorphs.minecraft(animal) || fieldHost || barn || animal instanceof MuskOx
                    || animal instanceof WildBoar || animal instanceof Wildebeest || animal instanceof SpiderMonkey
                    || animal instanceof DwarfChameleon || animal instanceof Ostrich
                    || animal instanceof LocalHost host && !host.restoredLocalCoat())
                && WildlifeMorphs.hasRoll(animal) && stored(animal) == null && !restoredMount(animal)
                && WildlifeMorphs.canRoll(animal)
                && region.getCenter().equals(animal.chunkPosition())
                && region.getChunk(region.getCenter().x(), region.getCenter().z()) instanceof ProtoChunk chunk
                && !(chunk instanceof ImposterProtoChunk)) {
            byte choice;
            if (animal instanceof LocalHost) choice = localChoice(animal, null, chunk);
            else if (animal instanceof MuskOx ox) {
                if (!whiteFace(ox, MobSpawns.planet(region))) {
                    insert.run();
                    return;
                }
                choice = 1;
            } else if (animal instanceof SpiderMonkey monkey) {
                if (!BirthHabitat.yucatan(monkey, MobSpawns.planet(region))) {
                    insert.run();
                    return;
                }
                choice = 1;
            } else if (animal instanceof Wildebeest gnu) {
                if (!BirthHabitat.blackBeard(gnu, MobSpawns.planet(region))) {
                    insert.run();
                    return;
                }
                choice = 1;
            } else if (animal instanceof Ostrich bird) {
                if (!BirthHabitat.southernOstrich(bird, MobSpawns.planet(region))) {
                    insert.run();
                    return;
                }
                choice = 1;
            } else if (animal instanceof WildBoar boar) {
                if (!BirthHabitat.tianShan(boar, null, chunk)) {
                    insert.run();
                    return;
                }
                choice = 2;
            } else if (barn) {
                if (!BirthHabitat.rufousBreast((HuntingOwl) animal, null, chunk)) {
                    insert.run();
                    return;
                }
                choice = 1;
            } else if (animal instanceof DwarfChameleon dwarf) {
                if (!dwarf.claimFreshCoat()) {
                    insert.run();
                    return;
                }
                choice = dwarfChoice(animal.getUUID(), BirthHabitat.fynbos(null, chunk, animal.blockPosition()));
            } else if (fieldHost) {
                boolean fresh = animal instanceof Gharial gharial ? gharial.claimFreshCoat()
                        : ((FreshFieldHost) animal).claimFreshCoat();
                if (!fresh) {
                    insert.run();
                    return;
                }
                choice = freshFieldChoice(animal, region, chunk);
            } else choice = generatedChoice(animal);
            var row = appendGenerated(chunk.getEntities(), animal.getUUID(), encoded(animal, choice), insert);
            // Previously an opossum had no proto attachment. Keep its three
            // charm opportunities open until players are available at admission.
            if (row != null && animal instanceof Opossum && bonusCandidate(RareCoat.roll(animal.getUUID())))
                row.putBoolean(Opossum.PENDING_CHARM, true);
            return;
        }
        insert.run();
    }

    // Give natural rare markings priority over the ordinary draw in proto chunks.
    static byte generatedFieldChoice(UUID id, boolean rareEnabled) {
        return rareEnabled && roll(id, false) == 0 ? SHINY : freshFieldChoice(id);
    }

    static byte generatedChoice(Entity animal) {
        return atAge(animal, generatedChoice(WildlifeMorphs.species(animal), animal.getUUID(), WildlifeMorphs.eligible(animal)));
    }

    static byte generatedChoice(String species, UUID id, boolean rareEnabled) {
        if (rareEnabled && roll(id, false) == 0) return SHINY;
        if (species.equals("walrus")) return 0;
        if (species.equals("giraffe")) return giraffeCoat(null, id);
        return fieldOrdinary(species, id);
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

    static CompoundTag appendGenerated(List<CompoundTag> records, UUID id, byte encodedCoat, Runnable insert) {
        int index = records.size();
        insert.run();
        // Never search existing records or guess if an insertion was cancelled or replaced.
        if (records.size() != index + 1) return null;
        CompoundTag row = records.get(index);
        if (!id.equals(row.read("UUID", UUIDUtil.CODEC).orElse(null))) return null;
        String key = AttachmentTarget.NBT_ATTACHMENT_KEY;
        CompoundTag data = row.getCompound(key).orElse(null);
        if (data == null) {
            if (row.contains(key)) return null;
            data = new CompoundTag();
            row.put(key, data);
        }
        if (data.contains(COAT_KEY)) return null;
        data.putByte(COAT_KEY, encodedCoat);
        return row;
    }

    // Only the natural pack insertion site knows the dyes are final and the fish is new.
    public static void naturalClownfish(TropicalFish fish) {
        if (saved == null || fish.fromBucket() || !Clownfish.host(fish)
                || !WildlifeMorphs.canRoll(fish) || stored(fish) != null) return;
        byte choice = fieldOrdinary("minecraft_tropical_fish", fish.getUUID());
        ((AttachmentTarget) fish).setAttached(saved, choice == 1 ? Clownfish.BAR : Clownfish.NATIVE);
    }

    // Only the two fresh wild insertion sites call this. Ambient birds skip chunk
    // generation. A general load callback would also see legacy birds without a saved coat.
    static void naturalWren(ServerLevel level, CanyonWren bird) {
        if (saved == null || !BirthHabitat.wrenCandidate(bird.getUUID()) || level.dimension() != Level.OVERWORLD
                || stored(bird) != null || !WildlifeMorphs.canRoll(bird) || bird.getAge() != 0
                || bird.hasCustomName() || bird.mayBeLeashed() || bird.isVehicle() || bird.isPassenger()
                || bird.isNoAi() || SmallFaunaStock.persistent(bird) || WildCompanions.bonded(bird)) return;
        if (BirthHabitat.wrenUpland(MobSpawns.planet(level), bird.blockPosition())) remember(bird, (byte) 1);
    }

    // Legacy snakes can have only their UUID. Only a new wild insertion may record a local override.
    static void naturalGarter(ServerLevel level, GarterSnake snake) {
        if (saved == null || !BirthHabitat.garterCandidate(snake.getUUID()) || level.dimension() != Level.OVERWORLD
                || stored(snake) != null || !WildlifeMorphs.canRoll(snake)
                || snake.hasCustomName() || snake.mayBeLeashed() || snake.isVehicle() || snake.isPassenger()
                || snake.isNoAi() || SmallFaunaStock.persistent(snake) || WildCompanions.bonded(snake)) return;
        if (BirthHabitat.garterBank(MobSpawns.planet(level), snake.blockPosition())) remember(snake, (byte) 1);
    }

    // One saved choice covers the flock. Fledging also creates NATURAL birds, outside these two insertion sites.
    static void naturalDove(ServerLevel level, RockDoveFlock flock) {
        if (saved == null || !BirthHabitat.doveCandidate(flock.getUUID()) || level.dimension() != Level.OVERWORLD
                || stored(flock) != null || !WildlifeMorphs.canRoll(flock)
                || flock.hasCustomName() || flock.mayBeLeashed() || flock.isVehicle() || flock.isPassenger()
                || flock.isNoAi() || SmallFaunaStock.persistent(flock) || WildCompanions.bonded(flock)) return;
        if (BirthHabitat.doveBadlands(level, flock.blockPosition())) remember(flock, (byte) 0);
    }

    public static void onSpawn(ServerLevel level, Entity animal) {
        if (animal instanceof TropicalFish) return;
        if (animal instanceof Opossum opossum && opossum.takePendingCharm()) {
            Byte ordinary = stored(animal);
            if (ordinary != null && ordinary >= 0 && ordinary <= 2 && WildlifeMorphs.eligible(animal)
                    && bonusCandidate(RareCoat.roll(animal.getUUID())) && carrier(level, animal) != null)
                remember(animal, SHINY);
            return;
        }
        if (saved == null || !WildlifeMorphs.hasRoll(animal) || stored(animal) != null || restoredMount(animal)) return;
        if (animal instanceof LocalHost host) {
            if (!host.restoredLocalCoat() && WildlifeMorphs.canRoll(animal))
                remember(animal, localChoice(animal, level, null));
            return;
        }
        if (animal instanceof MuskOx ox) {
            if (WildlifeMorphs.canRoll(ox) && whiteFace(ox, MobSpawns.planet(level))) remember(ox, (byte) 1);
            return;
        }
        if (animal instanceof SpiderMonkey monkey) {
            if (WildlifeMorphs.canRoll(monkey) && BirthHabitat.yucatan(monkey, MobSpawns.planet(level))) remember(monkey, (byte) 1);
            return;
        }
        if (animal instanceof Wildebeest gnu) {
            if (WildlifeMorphs.canRoll(gnu) && BirthHabitat.blackBeard(gnu, MobSpawns.planet(level))) remember(gnu, (byte) 1);
            return;
        }
        if (animal instanceof Ostrich bird) {
            if (WildlifeMorphs.canRoll(bird) && BirthHabitat.southernOstrich(bird, MobSpawns.planet(level))) remember(bird, (byte) 1);
            return;
        }
        if (animal instanceof WildBoar boar) {
            if (WildlifeMorphs.canRoll(boar) && BirthHabitat.tianShan(boar, level, null)) remember(boar, (byte) 2);
            return;
        }
        if (animal instanceof HuntingOwl owl && !owl.snowy()) {
            if (WildlifeMorphs.canRoll(owl) && BirthHabitat.rufousBreast(owl, level, null)) remember(owl, (byte) 1);
            return;
        }
        boolean freshOnly = freshField(animal) && admitsField(animal);
        // Restored fish keep their old UUID-only result even in the charm window.
        if (freshOnly || animal instanceof BrookTrout || animal instanceof ReefShark || animal instanceof Catfish) {
            boolean fresh = animal instanceof DwarfChameleon c ? c.claimFreshCoat()
                    : animal instanceof Tiger tiger ? tiger.claimFreshCoat()
                    : animal instanceof GardenEel eel ? eel.claimFreshCoat()
                    : animal instanceof Seahorse fish ? fish.claimFreshCoat()
                    : animal instanceof Sunfish sunfish ? sunfish.claimFreshCoat()
                    : animal instanceof Gharial gharial ? gharial.claimFreshCoat()
                    : animal instanceof RedPanda panda ? panda.claimFreshCoat()
                    : animal instanceof FreshFieldHost host && host.claimFreshCoat();
            if (!fresh) return;
        }
        if (animal instanceof Starfish star && !star.claimFreshAppearance(level)) return;
        if (freshOnly || animal instanceof Starfish || WildlifeMorphs.minecraft(animal)) {
            if (!WildlifeMorphs.canRoll(animal)) return;
            long roll = roll(animal.getUUID(), WildlifeMorphs.legacyRoll(animal));
            boolean rare = WildlifeMorphs.eligible(animal)
                    && (roll == 0 || bonusCandidate(roll) && carrier(level, animal) != null);
            // Keep natural and charm-promoted jungle tigers ahead of the independent field draw.
            if (rare) remember(animal, SHINY);
            else if (animal instanceof Starfish) return; // No ordinary overlay or attachment on a five-armed sprite.
            else if (animal instanceof DwarfChameleon)
                remember(animal, dwarfChoice(animal.getUUID(), BirthHabitat.fynbos(level, null, animal.blockPosition())));
            else remember(animal, freshOnly ? freshFieldChoice(animal, level, null)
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
        BucketFishSize.save(mob, stack);
        if (saved == null || (!WildlifeMorphs.hasRoll(mob) && !(mob instanceof Canary))) return;
        if (mob instanceof TropicalFish) {
            // The native dye components are copied onto the stack only after this hook.
            Byte value = stored(mob);
            if (Clownfish.known(value) && Clownfish.host(mob) && stack.is(Items.TROPICAL_FISH_BUCKET))
                CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> tag.putByte(STORED_COAT, value));
            return;
        }
        if (mob instanceof Seahorse || mob instanceof Bluegill || mob instanceof Mudskipper
                || mob instanceof Pupfish || mob instanceof Canary) {
            // Preserve the actual hit OR miss. Never manufacture a legacy UUID coat on capture.
            Byte choice = stored(mob);
            boolean keep = choice != null && (choice == FRESH_BASE || choice == FRESH_FIELD_A) && WildlifeMorphs.canRoll(mob);
            if (keep || mob instanceof Canary) CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> {
                if (keep) tag.putByte(STORED_COAT, choice);
                if (mob instanceof Canary bird) tag.putBoolean("CanaryMale", bird.male());
            });
            return;
        }
        // A visible base decodes to zero. Carry the explicit ordinary miss too.
        byte choice = (mob instanceof BrookTrout || mob instanceof Catfish) && Byte.valueOf(FRESH_BASE).equals(stored(mob))
                ? FRESH_BASE : encoded(mob, coat(mob));
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> tag.putByte(STORED_COAT, choice));
    }

    public static void releaseClownfish(TropicalFish fish, ItemStack source, CompoundTag tag) {
        if (saved == null || !Clownfish.host(fish) || !WildlifeMorphs.canRoll(fish)
                || !source.is(Items.TROPICAL_FISH_BUCKET)
                || !Clownfish.components(source) || stored(fish) != null) return;
        if (tag.get(STORED_COAT) instanceof ByteTag code && Clownfish.known(code.byteValue()))
            ((AttachmentTarget) fish).setAttached(saved, code.byteValue());
    }

    public static void loadBucket(Mob mob, CompoundTag tag) {
        BucketFishSize.load(mob, tag);
        // Only MobBucketItem.spawn has the original stack to validate all three components.
        if (mob instanceof TropicalFish) return;
        if (mob instanceof Canary bird) {
            bird.claimFreshCoat(); // A release UUID must not roll even when a legacy cage only saved sex.
            bird.setMale(tag.getBooleanOr("CanaryMale", bird.male()));
        }
        if (saved != null && WildlifeMorphs.hasRoll(mob)) {
            byte value = tag.getByteOr(STORED_COAT, (byte) -1);
            if (mob instanceof BrookTrout || mob instanceof Catfish) {
                // A release UUID must not turn a blank or retired tag into a new appearance.
                boolean known = tag.get(STORED_COAT) instanceof ByteTag
                        && (value >= 0 && value <= SHINY || value == FRESH_BASE || value == FRESH_FIELD_A);
                // This hook runs before Catfish restores its scale from the same bucket.
                if (mob instanceof Catfish && value == FRESH_FIELD_A)
                    known = known && tag.get("CatfishScale") instanceof FloatTag
                            && CatfishRules.normalScale(tag.getFloatOr("CatfishScale", Float.NaN));
                remember(mob, known ? value : (byte) 0);
                return;
            }
            if (mob instanceof Bluegill || mob instanceof Mudskipper || mob instanceof Pupfish || mob instanceof Canary) {
                // A retired slot cannot become a fresh marking on release.
                if (tag.get(STORED_COAT) instanceof ByteTag && (value == FRESH_BASE || value == FRESH_FIELD_A))
                    remember(mob, value);
                return;
            }
            // The common hook precedes Seahorse.setVariant. Inspect the saved host, not constructor yellow.
            if (mob instanceof Seahorse) {
                if (tag.getIntOr("Variant", -1) == SeahorseRules.Variant.YELLOW.ordinal()
                        && (value == FRESH_BASE || value == FRESH_FIELD_A)) remember(mob, value);
                return;
            }
            remember(mob, WildlifeMorphs.minecraft(mob) ? fieldResult(value) : value);
        }
    }
}
