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

public final class RhinoContent {
    private RhinoContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 1.7 x 1.8 (page 3): the sniffer's width and height. A creature: persistent, tracked far (it is watched from afar). */
    public static final EntityType<WhiteRhinoceros> WHITE_RHINOCEROS=EntityType.Builder.of(WhiteRhinoceros::new,MobCategory.CREATURE)
            .sized(WhiteRhinoceros.WIDE,WhiteRhinoceros.TALL).eyeHeight(WhiteRhinoceros.EYES).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("white_rhinoceros")));
    public static final Item WHITE_RHINOCEROS_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("white_rhinoceros_spawn_egg"))).spawns(WHITE_RHINOCEROS).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The most live rhinoceroses one player holds, for the land stock's ledger (BIG: a body 1.7 wide). */
    public static final int STOCK_MOST=3;

    /** The column rule of page 4: {@link MobSpawns#hotSavannaColumn}, nothing added. */
    public static boolean rhinoColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.hotSavannaColumn(planet,blockX,blockZ);}

    /** The level-side form: room to stand (1.8 tall), dry solid ground under it, then the column rule. */
    public static boolean onRhinoGround(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return rhinoColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@code BigFaunaContent.register()}. */
    public static void register() {
        // Idempotent, as the Big Fauna contents are: a test that boots the registries must not hit the frozen registry twice.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("white_rhinoceros"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("white_rhinoceros"),WHITE_RHINOCEROS);
        Registry.register(BuiltInRegistries.ITEM,id("white_rhinoceros_spawn_egg"),WHITE_RHINOCEROS_SPAWN_EGG);
        SpawnPlacements.register(WHITE_RHINOCEROS,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,WhiteRhinoceros::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(WHITE_RHINOCEROS_SPAWN_EGG));
    }
    /** Called from {@code BigFaunaContent.registerAttributes()}. No spawn-list entry: the land stock row is the only spawner. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(WHITE_RHINOCEROS,WhiteRhinoceros.createAttributes());
    }
}
