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
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

public final class OstrichContent {
    private OstrichContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .9 x 2.2: a camel's height. A creature: persistent, tracked far (a flock is watched from afar). */
    public static final EntityType<Ostrich> OSTRICH=EntityType.Builder.of(Ostrich::new,MobCategory.CREATURE)
            .sized(Ostrich.WIDE,Ostrich.TALL).eyeHeight(2.0F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("ostrich")));
    public static final Item OSTRICH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("ostrich_spawn_egg"))).spawns(OSTRICH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The stock row (the page): 6 most, 6 at once, groups of 3 to 6, a flock's spread, the far ring. HEAVY (.9 wide). */
    public static final int STOCK_MOST=6,STOCK_AT_ONCE=6,STOCK_GROUP_MIN=3,STOCK_GROUP_MAX=6;

    /** THE ROW'S DOMAIN: the shared hot savanna column of LF2-G0 and nothing else (not {@code meerkatColumn}, which includes WARM_SCRUB, the kangaroo's country). */
    public static boolean ostrichColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.hotSavannaColumn(planet,blockX,blockZ);}

    /** The level-side form: room to stand, solid dry ground under it, then the column rule. */
    public static boolean onSavanna(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()||!level.getBlockState(pos.above(2)).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return ostrichColumn(planet,pos.getX(),pos.getZ());
    }

    /** Called from {@code BigFaunaContent.register()}. */
    public static void register() {
        // Idempotent (as the bison is): a test that boots the registries and then calls BigFaunaContent.register() must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("ostrich"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("ostrich"),OSTRICH);
        Registry.register(BuiltInRegistries.ITEM,id("ostrich_spawn_egg"),OSTRICH_SPAWN_EGG);
        SpawnPlacements.register(OSTRICH,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Ostrich::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(OSTRICH_SPAWN_EGG));
    }
    /** Called from {@code BigFaunaContent.registerAttributes()}. No biome modification: no spawn-list entry. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(OSTRICH,Ostrich.createAttributes());
    }
}
