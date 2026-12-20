package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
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
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.StockBudget;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.TermiteMounds;
import org.realisticworldgen.planet.Wetlands;

import java.util.List;

/** BIG FAUNA BF-B1 (1.0, 2.5). The bison's entity type, spawn egg, spawn table and prairie column, called from the
 *  {@code BigFaunaContent} lines (the {@code HerdContent} pattern).
 *
 *  SPAWNING IS IN TWO LAYERS: the biome list below is the coarse filter, {@link #prairieColumn} (read through
 *  {@link Bison#checkSpawnRules}) is the real rule, asked of the planet model at the column. The stand-in for the steppe the mod
 *  does not have is the COOL band's grass country: {@link #prairie} is open grass in the cool thermal band on the wetter side of
 *  {@link Bison#STEPPE_SPLIT}, never a wetland, never under a closed canopy; the saiga takes the drier side. */
public final class BisonContent {
    private BisonContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 1.4 x 1.8 (BIG-FAUNA 1.0): a horse's width, a cow and a half tall. A creature: persistent, tracked far (a herd is watched from afar). */
    public static final EntityType<Bison> BISON=EntityType.Builder.of(Bison::new,MobCategory.CREATURE)
            .sized(Bison.WIDE,Bison.TALL).eyeHeight(1.45F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("bison")));
    public static final Item BISON_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("bison_spawn_egg"))).spawns(BISON).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The coarse biome list (BIG-FAUNA 1.0): the plains, and the mod's prairie potholes. */
    static final List<ResourceKey<Biome>> BISON_BIOMES=List.of(Biomes.PLAINS,Biomes.SUNFLOWER_PLAINS,FaunaBiomes.PRAIRIE_POTHOLES);
    /** The spawn weight and the group (a herd of 4 to 8). */
    static final int WEIGHT=8,LEAST=4,MOST=8;
    /** The most live bison one player holds, for the {@link StockBudget} ledger (BIG: a wide body). */
    public static final int STOCK_MOST=8;

    /** Habitability bounds of the prairie: from the steppe seam to just short of the woodland edge (a closed canopy has no bison). */
    public static final double PRAIRIE_LOW=Bison.STEPPE_SPLIT,PRAIRIE_HIGH=TermiteMounds.CANOPY_FROM;

    // ---------------------------------------------------------------- the prairie column

    /** The pure rule, over what it reads: dry land above the sea, not standing water, not a wetland, in the cool thermal band
     *  (over the boreal edge, up to the warm edge), with habitability from {@link #PRAIRIE_LOW} up to {@link #PRAIRIE_HIGH}. */
    public static boolean prairie(boolean aboveSea,boolean standingWater,boolean wetland,double thermal,double habitability) {
        if(!aboveSea||standingWater||wetland) return false;
        if(thermal<=Ecoregions.bandEdge(1)||thermal>Ecoregions.bandEdge(2)) return false;
        return habitability>=PRAIRIE_LOW&&habitability<PRAIRIE_HIGH;
    }
    public static boolean prairieColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        int sea=planet.config.seaLevel();
        boolean standing=Double.isFinite(column.water())&&column.water()>column.height()-.5;
        var at=planet.grid.facePoint(blockX,blockZ);
        var eco=planet.ecoregions();
        return prairie(column.height()>sea+TermiteMounds.ABOVE_SEA,standing,column.wetland()>=Wetlands.BIOME_BAR,
                eco.thermal(at.face(),at.u(),at.v(),column.height()),eco.habitability(at.face(),at.u(),at.v(),column,0));
    }
    /** The level-side form: room to stand, solid dry ground under it, then the column rule. */
    public static boolean onPrairie(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return prairieColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@code BigFaunaContent.register()}. */
    public static void register() {
        // Idempotent (as the moose is): a test that boots the registries and then calls BigFaunaContent.register() must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("bison"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("bison"),BISON);
        Registry.register(BuiltInRegistries.ITEM,id("bison_spawn_egg"),BISON_SPAWN_EGG);
        SpawnPlacements.register(BISON,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Bison::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(BISON_SPAWN_EGG));
    }
    /** Called from {@code BigFaunaContent.registerAttributes()} (the initializer, where the biome modification belongs). */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(BISON,Bison.createAttributes());
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BISON_BIOMES),MobCategory.CREATURE,BISON,WEIGHT,LEAST,MOST);
    }
}
