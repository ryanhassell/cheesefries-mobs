package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** VU-F2. The cave woodrat's entity type, its spawn egg, its three sounds (vanilla's own files, named in {@code sounds.json}) and the
 *  item tag of what it trades for. {@link #register()} is the type, egg and sounds (called from {@code WorldgenContent}, so the
 *  in-memory tests see them); {@link #registerAttributes()} reaches vanilla's attribute table by a mixin accessor, so it is the
 *  initializer's only.
 *
 *  Its spawn is the lava tubes' biome JSON ({@code ambient} list: weight 4, one or two), refined by
 *  {@link CaveWoodrat#checkSpawnRules}. The depths' WARM and OUTER floors are the hall's biome entry (weight 8), refused in the HOT and FAR zones by VU-F4. */
public final class CaveWoodratContent {
    private CaveWoodratContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** AMBIENT: the one category vanilla's spawner keeps rolling underground (a cave's bats are it). */
    public static final EntityType<CaveWoodrat> CAVE_WOODRAT=EntityType.Builder.of(CaveWoodrat::new,MobCategory.AMBIENT)
            .sized(CaveWoodrat.WIDTH,CaveWoodrat.HEIGHT).eyeHeight(.3F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("cave_woodrat")));
    public static final Item CAVE_WOODRAT_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("cave_woodrat_spawn_egg"))).spawns(CAVE_WOODRAT).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** What it trades for: amethyst shard, iron nugget, gold nugget, flint, charcoal, bone. */
    public static final TagKey<Item> TRINKETS=TagKey.create(Registries.ITEM,id("woodrat_trinkets"));

    public static final SoundEvent HURT=sound("mob.cave_woodrat.hurt"),DEATH=sound("mob.cave_woodrat.death"),
            DRUM=sound("mob.cave_woodrat.drum");
    private static SoundEvent sound(String name) {return SoundEvent.createVariableRangeEvent(id(name));}

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("cave_woodrat"),CAVE_WOODRAT);
        Registry.register(BuiltInRegistries.ITEM,id("cave_woodrat_spawn_egg"),CAVE_WOODRAT_SPAWN_EGG);
        Registry.register(BuiltInRegistries.SOUND_EVENT,HURT.location(),HURT);
        Registry.register(BuiltInRegistries.SOUND_EVENT,DEATH.location(),DEATH);
        Registry.register(BuiltInRegistries.SOUND_EVENT,DRUM.location(),DRUM);
        WoodratMidden.install();
        SpawnPlacements.register(CAVE_WOODRAT,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                CaveWoodrat::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(CAVE_WOODRAT_SPAWN_EGG));
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(CAVE_WOODRAT,CaveWoodrat.createAttributes());
    }
}
