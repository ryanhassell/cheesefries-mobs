package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

/** R293. What the deep sea floor has that vanilla does not: the giant isopod, and the meal it is.
 *
 *  <h2>Spawning, in two layers (R202)</h2>
 *  The coarse layer is the {@code water_creature} list of THIS MOD'S OWN two deep-floor biomes -- the brine pool of
 *  R217 and the hydrothermal vents of R216 -- written into their biome JSON, because those biomes are ours. The fine
 *  layer is {@link org.realisticworldgen.fabric.mob.MobSpawns#onIsopodFloor}, which asks the model for the pool's own
 *  window or the field's own outline at the column, and refuses everything else. There is no vanilla deep-ocean biome
 *  in the list at all, and that is deliberate: an isopod scattered over the abyssal plain because it is deep would be
 *  exactly the noise-scattering R202 forbids. It lives round the two features that feed it and nowhere else, which is
 *  also why finding one means something.
 *
 *  The COLD SEEP of R293's third clause needs no third rule. A brine pool's dressing lays mussel beds on the first
 *  blocks of its shore, and those beds ARE the seep; a rule that takes the pool's window has taken its seeps with it. */
public final class DeepFloorLife {
    private DeepFloorLife() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R293. A giant isopod: a block long over the plates and the fan, and a bit over half a block tall -- which is
     *  taller than the animal, and has to be, because a woodlouse ROLLED UP is a ball and the ball has to fit in the box
     *  its flat self walks about in. A WATER CREATURE, vanilla's category for the animals that live in the sea rather
     *  than drift at its surface, and tracked at a middling range because the interesting thing about it -- a dozen of
     *  them converging on something dead -- has to be visible from far enough off to notice it happening. */
    public static final EntityType<GiantIsopod> GIANT_ISOPOD=EntityType.Builder.of(GiantIsopod::new,MobCategory.WATER_CREATURE)
            .sized(1.0F,.55F).eyeHeight(.22F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("giant_isopod")));
    public static final Item GIANT_ISOPOD_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("giant_isopod_spawn_egg"))).spawns(GIANT_ISOPOD).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** R302, the use. Under the shell is a plate of white meat, and cooked it is worth what a steak is worth: this is
     *  the best food in the game that grows on nothing and is farmed by nobody, and it is forty metres under the sea on
     *  the far side of a brine pool. Raw it is poor, because raw shellfish is. */
    public static final Item RAW_ISOPOD=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("raw_isopod")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_ISOPOD=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("cooked_isopod")))
            .food(FoodRules.plain(8, .8F)));

    /** Two or three at a time. The weight is high WITHIN the two biomes, because the biomes themselves are a vanishing
     *  share of the sea floor: a brine pool a player swims down to should have isopods walking round its rim, and one
     *  isopod every three pools would read as a bug rather than as rarity. */
    static final int WEIGHT=20,LEAST=2,MOST=3;

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("giant_isopod"),GIANT_ISOPOD);
        Registry.register(BuiltInRegistries.ITEM,id("giant_isopod_spawn_egg"),GIANT_ISOPOD_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_isopod"),RAW_ISOPOD);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_isopod"),COOKED_ISOPOD);
        // IN_WATER rather than ON_GROUND, and the floor is the animal's own business: it does not float and nothing in
        // the water pushes it, so one placed anywhere in the column is on the bottom a second later. Asking vanilla's
        // ground placement for a spot forty metres under the sea asks it a question about air that has no answer there.
        SpawnPlacements.register(GIANT_ISOPOD,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                GiantIsopod::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->
                entries.accept(GIANT_ISOPOD_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(RAW_ISOPOD);entries.accept(COOKED_ISOPOD);
        });
    }
    /** Attributes reach vanilla's table by a mixin accessor: initializer only. There is no biome modification here at
     *  all, because both of this animal's biomes are this mod's own and carry it in their own JSON. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(GIANT_ISOPOD,GiantIsopod.createAttributes());
    }
}
