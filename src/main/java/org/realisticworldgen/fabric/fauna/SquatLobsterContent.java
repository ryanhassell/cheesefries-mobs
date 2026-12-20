package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** VU-F1. The blind squat lobster's entity type, its spawn egg, its bucket ("Bucket of Squat Lobsters": the vanilla bucket
 *  with the animal on it) and its three voices. No food item. {@code WorldgenContent} calls {@link #register()} and
 *  {@code RealisticWorldgen} {@link #registerAttributes()}, one line each, beside the crayfish.
 *
 *  The type is WATER_AMBIENT, so the biome entry of the lava tubes (weight 6, group 4 to 10) is what spawns it, and the
 *  entity's own rule ({@link SquatLobster#checkSpawnRules}) keeps it to still water at a bed in a volcanic cave, away from
 *  heat, at most {@link SquatLobsterPool#MAX_MEMBERS} to a pool. The warm pools of the Volcanic Depths join with VU-F4 (the zone is the model's, not the biome's).
 *
 *  The sounds are the mod's own events over vanilla's files (sounds.json names {@code minecraft:entity.tropical_fish.hurt} and
 *  the like), so there is no new audio. */
public final class SquatLobsterContent {
    private SquatLobsterContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** A third of a block across and .3 high: smaller than the crayfish (.5 by .25 long, but a squat lobster's claws are its length). */
    public static final EntityType<SquatLobster> SQUAT_LOBSTER=EntityType.Builder.of(SquatLobster::new,MobCategory.WATER_AMBIENT)
            .sized(SquatLobster.WIDTH,SquatLobster.HEIGHT).eyeHeight(.2F).clientTrackingRange(6)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("squat_lobster")));
    public static final Item SQUAT_LOBSTER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("squat_lobster_spawn_egg"))).spawns(SQUAT_LOBSTER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Vanilla's own mob bucket, one item per colour variant so each shows its own sprite: the animal comes back as it left
     *  (the entity data in the stack names the variant; an item given from the creative tab carries its variant by default),
     *  and a bucketed one stays (it is the player's). Index is the variant's ordinal. */
    private static final Item[] BUCKETS=bucketItems();
    private static Item[] bucketItems() {
        var out=new Item[SquatLobsterVariant.values().length];
        for(var v:SquatLobsterVariant.values()) {
            var tag=new net.minecraft.nbt.CompoundTag();
            SquatLobster.writeVariant(tag,v);
            out[v.id()]=new MobBucketItem(SQUAT_LOBSTER,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
                    new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id(v.bucketItemId()))).stacksTo(1)
                            .component(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA,
                                    net.minecraft.world.item.component.CustomData.of(tag)));
        }
        return out;
    }
    public static Item bucket(SquatLobsterVariant variant) {return BUCKETS[variant.id()];}

    public static final SoundEvent HURT=sound("mob.squat_lobster.hurt");
    public static final SoundEvent DEATH=sound("mob.squat_lobster.death");
    public static final SoundEvent FLICK=sound("mob.squat_lobster.flick");
    private static SoundEvent sound(String name) {return SoundEvent.createVariableRangeEvent(id(name));}

    /** Called from {@code WorldgenContent}, beside the other animals, so the in-memory tests see the entity too. */
    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("squat_lobster"),SQUAT_LOBSTER);
        Registry.register(BuiltInRegistries.ITEM,id("squat_lobster_spawn_egg"),SQUAT_LOBSTER_SPAWN_EGG);
        for(var v:SquatLobsterVariant.values()) Registry.register(BuiltInRegistries.ITEM,id(v.bucketItemId()),bucket(v));
        Registry.register(BuiltInRegistries.SOUND_EVENT,id("mob.squat_lobster.hurt"),HURT);
        Registry.register(BuiltInRegistries.SOUND_EVENT,id("mob.squat_lobster.death"),DEATH);
        Registry.register(BuiltInRegistries.SOUND_EVENT,id("mob.squat_lobster.flick"),FLICK);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->{for(var v:SquatLobsterVariant.values()) entries.accept(bucket(v));});
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(SQUAT_LOBSTER_SPAWN_EGG));
        // Placed IN water on the floor of whatever it is put in: the rule says which water.
        SpawnPlacements.register(SQUAT_LOBSTER,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,SquatLobster::checkSpawnRules);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(SQUAT_LOBSTER,SquatLobster.createAttributes());
    }
}
