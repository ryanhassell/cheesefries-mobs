package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;

import java.util.function.Supplier;

/** BIRDS (SF2-19). The registration of the ptarmigan (the robin, kingfisher and hummingbird register in FaunaTwoContent and RobinContent). It is MISC (the stock puts it down; vanilla's spawner never does), has a spawn egg and no other item, and is handed to the stock
 *  ({@link SmallFaunaStock#bind}). Hitboxes are the size table of 2.1. Registering ROBIN and HUMMINGBIRD is also what makes generated woven
 *  hollow clutches theirs ({@code HollowTable.clutchSpecies}: a clutch is a species' only when its type exists). */
public final class PerchersContent {
    private PerchersContent() {}

    private static ResourceKey<EntityType<?>> typeKey(String id) {
        return ResourceKey.create(Registries.ENTITY_TYPE,Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,id));
    }
    private static <T extends Mob> EntityType<T> type(String id,EntityType.EntityFactory<T> factory,float width,float height,float eye) {
        return EntityType.Builder.of(factory,MobCategory.MISC).sized(width,height).eyeHeight(eye).clientTrackingRange(10).build(typeKey(id));
    }
    private static Item egg(String id,Supplier<EntityType<? extends Mob>> type) {
        return new SpawnEggItem(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,id+"_spawn_egg"))).spawns(type.get()).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    }

    /** 2.1: ptarmigan .45 x .55. */
    public static final EntityType<Ptarmigan> PTARMIGAN=type("ptarmigan",Ptarmigan::new,.45F,.55F,.45F);

    public static final Item PTARMIGAN_SPAWN_EGG=egg("ptarmigan",()->PTARMIGAN);

    private static <T extends Mob> void register(String id,EntityType<T> type,Item egg,SpawnPlacements.SpawnPredicate<T> rules) {
        var ns=RealisticWorldgen.ID;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,Identifier.fromNamespaceAndPath(ns,id),type);
        Registry.register(BuiltInRegistries.ITEM,Identifier.fromNamespaceAndPath(ns,id+"_spawn_egg"),egg);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(egg));
        // Put down by the stock; an egg or a command may put one anywhere.
        SpawnPlacements.register(type,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,rules);
        SmallFaunaStock.bind(id,type);
    }
    public static void registerPtarmigan() {register("ptarmigan",PTARMIGAN,PTARMIGAN_SPAWN_EGG,(t,l,r,p,rnd)->true);}

    // Written literally: EntitySidesTests reads these lines from the source to install the attributes (Fabric's mixin does not run in JUnit).
    public static void ptarmiganAttributes() {FabricDefaultAttributeRegistry.register(PTARMIGAN,Ptarmigan.createAttributes());}
}
