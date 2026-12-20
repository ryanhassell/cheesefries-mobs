package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

public final class WildebeestContent {
    private WildebeestContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 1.0 x 1.4, HEAVY (a cow is .9 x 1.4). A creature: persistent, tracked far (a herd is watched from afar). */
    public static final EntityType<Wildebeest> WILDEBEEST=EntityType.Builder.of(Wildebeest::new,MobCategory.CREATURE)
            .sized(Wildebeest.WIDE,Wildebeest.TALL).eyeHeight(1.2F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("wildebeest")));
    public static final Item WILDEBEEST_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("wildebeest_spawn_egg"))).spawns(WILDEBEEST).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The stock row's numbers (page 4): most 14, 14 at once, groups of 8 to 14. */
    public static final int STOCK_MOST=14,STOCK_AT_ONCE=14,STOCK_GROUP_MIN=8,STOCK_GROUP_MAX=14;

    /** The column rule (the row's domain): the G0 hot savanna rule, one column read. */
    public static boolean wildebeestColumn(PlanetModel planet,int blockX,int blockZ) {
        return MobSpawns.hotSavannaColumn(planet,blockX,blockZ);
    }
    /** The level-side form: room to stand, solid dry ground under it, then the column rule. */
    public static boolean onSavanna(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return wildebeestColumn(planet,pos.getX(),pos.getZ());
    }

    /** Called from {@code BigFaunaContent.register()}. */
    public static void register() {
        // Idempotent (as the saiga is): a test that boots the registries and then calls BigFaunaContent.register() must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("wildebeest"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("wildebeest"),WILDEBEEST);
        Registry.register(BuiltInRegistries.ITEM,id("wildebeest_spawn_egg"),WILDEBEEST_SPAWN_EGG);
        SpawnPlacements.register(WILDEBEEST,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Wildebeest::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(WILDEBEEST_SPAWN_EGG));
    }
    /** Called from {@code BigFaunaContent.registerAttributes()}. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(WILDEBEEST,Wildebeest.createAttributes());
    }
}
