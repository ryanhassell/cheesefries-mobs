package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.FoodRules;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;

public final class ParrotfishContent {
    private ParrotfishContent() {}
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"midnight_parrotfish");
    private static final Identifier EGG_ID=ID.withSuffix("_spawn_egg");
    public static final EntityType<Parrotfish> TYPE=EntityType.Builder.of(Parrotfish::new,MobCategory.MISC)
            .sized(.8F,.5F).eyeHeight(.32F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,ID));
    public static final Item EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,EGG_ID)).spawns(TYPE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    private static final Identifier RAW=ID.withPrefix("raw_"),COOKED=ID.withPrefix("cooked_");
    public static final Item FISH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,RAW))
            .food(FoodRules.plain(2,.1F)));
    public static final Item MEAL=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,COOKED))
            .food(FoodRules.plain(5,.6F)));

    static boolean canSpawn(net.minecraft.world.level.LevelAccessor level,net.minecraft.core.BlockPos pos) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&ReefSharkContent.reefSharkColumn(planet,pos.getX(),pos.getZ())
                &&!level.getBiome(pos).is(org.realisticworldgen.fabric.fauna.FaunaBiomes.KELP_FOREST)
                &&Parrotfish.reef(level,pos);
    }
    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(ID))return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,ID,TYPE);
        Registry.register(BuiltInRegistries.ITEM,EGG_ID,EGG);
        Registry.register(BuiltInRegistries.ITEM,RAW,FISH);
        Registry.register(BuiltInRegistries.ITEM,COOKED,MEAL);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(FISH);
            entries.accept(MEAL);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(EGG));
        SpawnPlacements.register(TYPE,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,
                (type,level,reason,pos,rng)->reason==EntitySpawnReason.NATURAL
                        ? ParrotfishContent.canSpawn(level,pos)
                        : level.getFluidState(pos).is(FluidTags.WATER));
        MoreFaunaRows.bind("midnight_parrotfish",TYPE);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(TYPE,Parrotfish.createAttributes());
    }
}
