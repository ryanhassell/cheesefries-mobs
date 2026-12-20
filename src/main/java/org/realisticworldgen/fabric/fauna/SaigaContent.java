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

/** BIG FAUNA BF-B5 (1.0, 1.6, 2.5). The saiga's entity type, spawn egg, spawn table and steppe column, called from the
 *  {@link BigFaunaContent} lines (the {@link BisonContent} pattern).
 *
 *  <p>SPAWNING IS IN TWO LAYERS: the biome list below is the coarse filter, {@link #steppeColumn} (read through
 *  {@link Saiga#checkSpawnRules}) is the real rule, asked of the planet model at the column. The mod has no steppe biome, so the
 *  stand-in is the cold plains' DRY side: open grass in the boreal and cool thermal bands whose habitability is UNDER
 *  {@link #STEPPE_HIGH} (.15 since BF-CENSUS-4, user yes 2026-11-10). The bison takes the wetter side from {@link Bison#STEPPE_SPLIT} (.11, unmoved),
 *  so the two herds now share the strip .11 to .15 ({@code SaigaBehaviourTests} pins both numbers).
 *
 *  <p><b>The seam is a habitability value.</b> The design (1.0) calls it "moisture under {@code Bison.STEPPE_SPLIT}"; in the code
 *  {@code STEPPE_SPLIT} is a value on {@code Ecoregions.habitability} (0 dry to 1 closed forest) and BF-B1 reads it as one, so this
 *  class does the same: it is the number both animals compare with, whatever it is called. */
public final class SaigaContent {
    private SaigaContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .6 x .9 (BIG-FAUNA 1.0): a goat's length, a little under a goat's height. A creature: persistent, tracked far (a herd is watched from afar). */
    public static final EntityType<Saiga> SAIGA=EntityType.Builder.of(Saiga::new,MobCategory.CREATURE)
            .sized(Saiga.WIDE,Saiga.TALL).eyeHeight(.75F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("saiga")));
    public static final Item SAIGA_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("saiga_spawn_egg"))).spawns(SAIGA).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The coarse biome list (BIG-FAUNA 1.0): the plains and the snowy plains. */
    static final List<ResourceKey<Biome>> SAIGA_BIOMES=List.of(Biomes.PLAINS,Biomes.SNOWY_PLAINS);
    /** The spawn weight and the group (a herd of 6 to 12). The weight is the bison's eight so the cold lists keep vanilla's
     *  half ({@code SpawnTableTests}); the land stock ({@code LandStock}) tops the herds up to twelve. */
    static final int WEIGHT=8,LEAST=6,MOST=12;
    /** The most live saiga one player holds, for the {@link StockBudget} ledger. */
    public static final int STOCK_MOST=12;

    /** The steppe's bounds on the thermal field: above the polar band's edge (a saiga does not live on the ice) up to the top of the
     *  cool band (the boreal and cool steppe zones, 1.0), and under the seam on the habitability continuum. */
    public static final double COLDEST=Ecoregions.bandEdge(0),WARMEST=Ecoregions.bandEdge(2),STEPPE_HIGH=.15;
    /* BF-CENSUS-4 (user yes, 2026-11-10, from the census sweeps): the saiga's seam is its OWN number, .15, no longer {@link Bison#STEPPE_SPLIT} (.11, the bison's
     *  bar, unmoved). Between .11 and .15 both herds may live: the bison's wetter edge and the saiga's drier reach overlap on that strip. */

    // ---------------------------------------------------------------- the steppe column

    /** The pure rule, over what it reads: dry land above the sea, not standing water, not a wetland, in the boreal and cool thermal
     *  bands (over the polar edge, up to the warm edge), with habitability UNDER {@link #STEPPE_HIGH}. */
    public static boolean steppe(boolean aboveSea,boolean standingWater,boolean wetland,double thermal,double habitability) {
        return steppe(aboveSea,standingWater,wetland,thermal,habitability,STEPPE_HIGH);
    }
    /** The same rule with the seam passed in (BF-CENSUS-3: the rule above calls this with {@link #STEPPE_HIGH}). */
    static boolean steppe(boolean aboveSea,boolean standingWater,boolean wetland,double thermal,double habitability,double seam) {
        if(!aboveSea||standingWater||wetland) return false;
        if(!thermalOk(thermal)) return false;
        return habitabilityOk(habitability,seam);
    }
    // The steppe's last two clauses, shared by the rule above and by the census (BF-CENSUS-2).
    static boolean thermalOk(double thermal) {return thermal>COLDEST&&thermal<=WARMEST;}
    static boolean habitabilityOk(double habitability) {return habitabilityOk(habitability,STEPPE_HIGH);}
    static boolean habitabilityOk(double habitability,double seam) {return habitability<seam;}
    /** Census: the rule is aboveSea && notStanding && notWetland && thermal in (-.40,.13] && habitability under STEPPE_HIGH. The thermal
     *  band is split into its two edges as well, to show which side binds. */
    static final String[] CLAUSES={"aboveSea","notStanding","notWetland","thermal>-.40","thermal<=.13","habitability<seam"};
    static boolean[] clauses(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        int sea=planet.config.seaLevel();
        var at=planet.grid.facePoint(blockX,blockZ);
        var eco=planet.ecoregions();
        double thermal=eco.thermal(at.face(),at.u(),at.v(),column.height());
        boolean standing=Double.isFinite(column.water())&&column.water()>column.height()-.5;
        return new boolean[] {column.height()>sea+TermiteMounds.ABOVE_SEA,!standing,column.wetland()<Wetlands.BIOME_BAR,
                thermal>COLDEST,thermal<=WARMEST,habitabilityOk(eco.habitability(at.face(),at.u(),at.v(),column,0))};
    }
    public static boolean steppeColumn(PlanetModel planet,int blockX,int blockZ) {
        return steppeColumn(planet,blockX,blockZ,STEPPE_HIGH);
    }
    /** The same rule with the seam passed in (BF-CENSUS-3). */
    static boolean steppeColumn(PlanetModel planet,int blockX,int blockZ,double seam) {
        var column=planet.column(blockX,blockZ);
        int sea=planet.config.seaLevel();
        boolean standing=Double.isFinite(column.water())&&column.water()>column.height()-.5;
        var at=planet.grid.facePoint(blockX,blockZ);
        var eco=planet.ecoregions();
        return steppe(column.height()>sea+TermiteMounds.ABOVE_SEA,standing,column.wetland()>=Wetlands.BIOME_BAR,
                eco.thermal(at.face(),at.u(),at.v(),column.height()),eco.habitability(at.face(),at.u(),at.v(),column,0),seam);
    }
    /** The level-side form: room to stand, solid dry ground under it, then the column rule. */
    public static boolean onSteppe(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return steppeColumn(planet,pos.getX(),pos.getZ());
    }


    // ---------------------------------------------------------------- registration

    /** Called from {@code BigFaunaContent.register()}. */
    public static void register() {
        // Idempotent (as the moose and bison are): a test that boots the registries and then calls BigFaunaContent.register() must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("saiga"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("saiga"),SAIGA);
        Registry.register(BuiltInRegistries.ITEM,id("saiga_spawn_egg"),SAIGA_SPAWN_EGG);
        SpawnPlacements.register(SAIGA,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Saiga::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(SAIGA_SPAWN_EGG));
    }
    /** Called from {@code BigFaunaContent.registerAttributes()}. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(SAIGA,Saiga.createAttributes());
    }
    /** Called from {@code BigFaunaContent.registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form). */
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(SAIGA_BIOMES),MobCategory.CREATURE,SAIGA,WEIGHT,LEAST,MOST);
    }
}
