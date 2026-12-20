package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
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
import org.realisticworldgen.fabric.RiverEntityCurrent;
import org.realisticworldgen.fabric.mob.OtterPrey;

public final class SculpinContent {
    private SculpinContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .35 by .2 (design 2.1): the smallest fish but the minnow. */
    public static final EntityType<Sculpin> SCULPIN=EntityType.Builder.of(Sculpin::new,MobCategory.MISC)
            .sized(Sculpin.WIDTH,Sculpin.HEIGHT).eyeHeight(.12F).clientTrackingRange(4)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("sculpin")));
    public static final Item SCULPIN_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("sculpin_spawn_egg"))).spawns(SCULPIN).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Vanilla's own mob bucket: the fish comes back as it left, and a bucketed one stays (it is the player's). */
    public static final Item BUCKET_OF_SCULPIN=new MobBucketItem(SCULPIN,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_sculpin"))).stacksTo(1));
    /** A player kill yields one catch for scavengers. Predators already get their own catch through OtterPrey. */
    public static final Item RAW_SCULPIN=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_sculpin"))));

    /** Ticks an otter takes to eat one in its jaws: a cod is 80, a sculpin is a mouthful. */
    public static final int OTTER_EAT_TICKS=40;

    /** Called from the sculpin slot of {@code SmallFaunaContent.register()}. */
    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("sculpin"),SCULPIN);
        Registry.register(BuiltInRegistries.ITEM,id("sculpin_spawn_egg"),SCULPIN_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_sculpin"),BUCKET_OF_SCULPIN);
        Registry.register(BuiltInRegistries.ITEM,id("raw_sculpin"),RAW_SCULPIN);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_SCULPIN));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(SCULPIN_SPAWN_EGG));
        // An egg or a bucket puts it in any water; the stock has its own rules (the table row).
        SpawnPlacements.register(SCULPIN,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Sculpin::checkSpawnRules);
        // The river moves it at the bed animals' coupling (.05, like the crayfish); nothing else does.
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Sculpin?SculpinRules.COUPLING:Double.NaN);

        OtterPrey.registerRaw(FoodWeb.SCULPIN,RAW_SCULPIN,OTTER_EAT_TICKS);
        // The stock puts it down (a row with no animal bound is skipped).
        SmallFaunaStock.bind("sculpin",SCULPIN);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(SCULPIN,Sculpin.createAttributes());
    }
}
