package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** CRAYFISH. The crayfish entity, its spawn egg, the two block tags its behaviour and its water read, and its place in
 *  the river's current. Food, bucket, stock and sounds are the later cards' and add to this class.
 *
 *  The entity is MISC (ABUNDANCE 2.5, AB-5), which vanilla's spawner never rolls for it (the stock does, CF-3): the
 *  category only sets despawn and which cap it is counted in. MISC has no cap (max -1), so a river full of crayfish no
 *  longer takes 12 of the 20 places vanilla's WATER_AMBIENT cap gives cod, salmon and the small-fauna fish. Javap, 26.3:
 *  MISC removes at once beyond 128 blocks (WATER_AMBIENT: 64) and at random beyond 32 after 600 idle ticks (every
 *  category: 32); {@link Crayfish#checkDespawn} keeps the old 64-block distance. Like a fish it goes when no player is
 *  near, so the stock stays bounded; {@code Mob.checkDespawn} skips any mob that {@code isPersistenceRequired()} -- which
 *  a name tag sets -- or whose {@code requiresCustomPersistence()} is true, which is where CF-6 puts the bucketed one. */
public final class CrayfishContent {
    private CrayfishContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** What makes a refuge: stone, cobble, logs, mangrove roots, drowned wood and the mod's rocks. */
    public static final TagKey<Block> REFUGE=TagKey.create(Registries.BLOCK,id("crayfish_refuge"));
    /** The beds a crayfish lives over (CF-3's water rule reads it). */
    public static final TagKey<Block> BEDS=org.realisticworldgen.fabric.mob.MobSpawns.CRAYFISH_BEDS;

    /** What lures crayfish at night: any fish, rotten flesh, crab meat (2.7). */
    public static final TagKey<Item> BAIT=TagKey.create(Registries.ITEM,id("crayfish_bait"));

    /** Half a block across and a quarter high: smaller than the hermit crab (.7 by .6). */
    public static final EntityType<Crayfish> CRAYFISH=EntityType.Builder.of(Crayfish::new,MobCategory.MISC)
            .sized(.5F,.25F).eyeHeight(.15F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("crayfish")));
    public static final Item CRAYFISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("crayfish_spawn_egg"))).spawns(CRAYFISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** Food (2.7): a crayfish is a small meal, vanilla tropical fish's size raw (1 and .1), and cooked a little over
     *  half a cooked cod (3 and .6). Both are in {@code realistic_worldgen:meat}. */
    public static final Item RAW_CRAYFISH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_crayfish")))
            .food(FoodRules.plain(1, .1F)));
    public static final Item COOKED_CRAYFISH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_crayfish")))
            .food(FoodRules.plain(3, .6F)));

    /** CF-6 (2.7): a bucket of crayfish, vanilla's own mob bucket: the animal comes back as it left, colour kept. */
    public static final Item BUCKET_OF_CRAYFISH=new MobBucketItem(CRAYFISH,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_crayfish"))).stacksTo(1));

    /** The soft beds it digs into when no stone is near: mud, clay, dirt, sand and gravel. */
    public static boolean diggable(BlockState state) {
        return state.is(Blocks.MUD)||state.is(Blocks.CLAY)||state.is(Blocks.DIRT)||state.is(Blocks.COARSE_DIRT)
                ||state.is(Blocks.GRAVEL)||state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)||state.is(RockContent.GRAVELS_TAG);
    }

    /** Called from {@link WorldgenContent}, beside the other animals, so the in-memory tests see the entity too. */
    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("crayfish"),CRAYFISH);
        Registry.register(BuiltInRegistries.ITEM,id("crayfish_spawn_egg"),CRAYFISH_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_crayfish"),RAW_CRAYFISH);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_crayfish"),COOKED_CRAYFISH);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_crayfish"),BUCKET_OF_CRAYFISH);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_CRAYFISH));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(RAW_CRAYFISH);entries.accept(COOKED_CRAYFISH);
        });
        // Placed IN water on the sea floor of whatever it is put in: the rule says which water.
        SpawnPlacements.register(CRAYFISH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Crayfish::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(CRAYFISH_SPAWN_EGG));
        // The stock: crayfish kept in the water round a player, the SalmonRun way (CF-3).
        CrayfishStock.register();
        // The river takes it along barely (.03 of the water's push) and a flip a little more (.30); nothing else does.
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Crayfish c?(c.working()==Crayfish.Work.FLIP?.30:.03):Double.NaN);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(CRAYFISH,Crayfish.createAttributes());
    }
}
