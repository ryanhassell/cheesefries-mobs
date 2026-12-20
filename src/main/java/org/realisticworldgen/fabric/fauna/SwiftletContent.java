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

/** SMALL FAUNA 2.14 (SF2-20). The cave swiftlet flock's entity type, spawn egg and registration, called from the {@code swiftlet_flock} slot of
 *  {@link FaunaTwoContent}.
 *
 *  THE ID IS THE SPECIES' OWN, {@code cave_swiftlet} ({@code BirdEggs.Species.CAVE_SWIFTLET.entity()}), not the stock row's
 *  {@code swiftlet_flock}: the egg clock ({@code LevelClock.chickType}) and the generated cups ({@code NestGen.cup}, whose "no eggs unless the
 *  swiftlet's own type exists" check reads it) look the type up by that id, so registering it is what turns the cave cups into live clutches.
 *  The row still binds by its own id ({@code SmallFaunaStock.bind("swiftlet_flock", ...)}). */
public final class SwiftletContent {
    private SwiftletContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a flock box of 2.0 by 1.0 (the size table's "flock 2.0 x 1.0"; its members are drawn, never entities). MISC like every stocked type. */
    public static final EntityType<SwiftletFlock> CAVE_SWIFTLET=EntityType.Builder.<SwiftletFlock>of(SwiftletFlock::new,MobCategory.MISC)
            .sized(2.0F,1.0F).eyeHeight(.5F).clientTrackingRange(6)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("cave_swiftlet")));
    /** 2.0.5: no raw item, no bucket; a spawn egg only. */
    public static final Item CAVE_SWIFTLET_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("cave_swiftlet_spawn_egg"))).spawns(CAVE_SWIFTLET).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("cave_swiftlet"),CAVE_SWIFTLET);
        Registry.register(BuiltInRegistries.ITEM,id("cave_swiftlet_spawn_egg"),CAVE_SWIFTLET_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(CAVE_SWIFTLET_SPAWN_EGG));
        // Put down by the stock in a karst cave at dusk and by night (and now and then by day); an egg or a command may put it anywhere.
        SpawnPlacements.register(CAVE_SWIFTLET,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,(t,l,r,p,rnd)->true);
        SmallFaunaStock.bind("swiftlet_flock",CAVE_SWIFTLET);
        // Nestlings of a swiftlet cup join the nearest flock (A4); every other species keeps whatever hook was there.
        LevelClock.FLEDGER=SwiftletFlock.fledger(LevelClock.FLEDGER);
    }
    // Written literally: EntitySidesTests reads this line from the source to install the attributes.
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(CAVE_SWIFTLET,SwiftletFlock.createAttributes());
    }
}
