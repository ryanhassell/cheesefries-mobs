package org.realisticworldgen.fabric.fauna;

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
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.LevelClock;

/** SMALL FAUNA 2.15 (SF2-21). The snow bunting flock's entity type, spawn egg and registration, called from the {@code bunting_flock} slot of
 *  {@link FaunaTwoContent}.
 *
 *  THE ID IS THE SPECIES' OWN, {@code snow_bunting} ({@code BirdEggs.Species.SNOW_BUNTING.entity()}), not the stock row's
 *  {@code bunting_flock}: the egg clock ({@code LevelClock.chickType}) looks the type up by that id, so registering it is what lets a
 *  crevice nest's clutch hatch (its nestlings otherwise hold in the nest), and {@code #realistic_worldgen:eats/ice_worm} lists it. The row
 *  still binds by its own id ({@code SmallFaunaStock.bind("bunting_flock", ...)}). */
public final class BuntingContent {
    private BuntingContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a flock box of 2.5 by .8 (its members are drawn, never entities). MISC like every stocked type. */
    public static final EntityType<BuntingFlock> SNOW_BUNTING=EntityType.Builder.<BuntingFlock>of(BuntingFlock::new,MobCategory.MISC)
            .sized(2.5F,.8F).eyeHeight(.4F).clientTrackingRange(6)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("snow_bunting")));
    /** 2.0.5: no raw item, no bucket; a spawn egg only. */
    public static final Item SNOW_BUNTING_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("snow_bunting_spawn_egg"))).spawns(SNOW_BUNTING).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("snow_bunting"),SNOW_BUNTING);
        Registry.register(BuiltInRegistries.ITEM,id("snow_bunting_spawn_egg"),SNOW_BUNTING_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(SNOW_BUNTING_SPAWN_EGG));
        // Put down by the stock on tundra, patterned ground and glacier edges by day; an egg or a command may put it anywhere.
        SpawnPlacements.register(SNOW_BUNTING,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,(t,l,r,p,rnd)->true);
        SmallFaunaStock.bind("bunting_flock",SNOW_BUNTING);
        // Nestlings of a crevice nest join the nearest bunting flock (A4); every other species keeps whatever hook was there.
        LevelClock.FLEDGER=BuntingFlock.fledger(LevelClock.FLEDGER);
    }
    // Written literally: EntitySidesTests reads this line from the source to install the attributes.
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(SNOW_BUNTING,BuntingFlock.createAttributes());
    }
}
