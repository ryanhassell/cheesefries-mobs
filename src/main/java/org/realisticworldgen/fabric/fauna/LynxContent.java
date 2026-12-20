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
import org.realisticworldgen.fabric.mob.Trees;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.TreeHollows;

import java.util.List;

/** MORE FAUNA MF-B5 (lynx.md 4). The lynx's entity type, spawn egg, registration, biome list and column rule. Called from
 *  {@link MoreFaunaContent} (one line under its SLOT in each of the three hub methods).
 *
 *  <p>SPAWNING IS IN TWO LAYERS, as every animal here does it: the biome list below is the coarse filter ({@code addSpawn}, gated on
 *  {@link MoreFaunaContent#live}), and the real rule is {@link #lynxWoodColumn}, read from the planet model's own fields at the
 *  column through {@link Lynx#checkSpawnRules}. The land stock's row (in {@code LandStock.moreFauna()}) carries the animal into every
 *  wood near a player. RUN1 rule S: no chunk-generation weight on the lists that are already over their share. */
public final class LynxContent {
    private LynxContent() {}
    public static final String ID="lynx";
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .6 wide, .8 tall: an ocelot's width, a wolf's height (3). A creature, so it persists. */
    public static final EntityType<Lynx> LYNX=EntityType.Builder.of(Lynx::new,MobCategory.CREATURE)
            .sized(Lynx.WIDE,Lynx.TALL).eyeHeight(Lynx.EYES).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item LYNX_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("lynx_spawn_egg"))).spawns(LYNX).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn: a solitary animal or a mother and her kitten (1 to 2), rare in the list. */
    static final int WEIGHT=2,LEAST=1,MOST=2;
    /** The lists that take weight (RUN1 rule S): the taigas and the open woods. FOREST, FLOWER_FOREST, DARK_FOREST, BIRCH_FOREST and
     *  OLD_GROWTH_BIRCH_FOREST are grandfathered at their cap and take none, and GROVE (grandfathered at 46, its real weight) is dropped
     *  from the page's list as RUN1 rule S says (weight 2 would breach the cap); the stock row covers them all. */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.TAIGA,Biomes.SNOWY_TAIGA,Biomes.OLD_GROWTH_PINE_TAIGA,
            Biomes.OLD_GROWTH_SPRUCE_TAIGA,Biomes.WINDSWEPT_FOREST,Biomes.PALE_GARDEN);

    /** The land stock's row (lynx.md 4): most, at once, group, spread (the FAR ring: it is shy). */
    public static final int STOCK_MOST=2,STOCK_AT_ONCE=1,STOCK_GROUP_MIN=1,STOCK_GROUP_MAX=2,STOCK_SPREAD=1;

    // ---------------------------------------------------------------- the column rule

    /** The band of the stand at most this: band 1 is the boreal taiga, band 2 the cool mixed wood; the warm woods are not its. */
    public static final int LYNX_BAND=2;
    /** The lynx's wood, pure: nut wood (a wood of the boreal and temperate bands, so never treeless cold range or tundra) whose band is
     *  at most {@link #LYNX_BAND}. */
    public static boolean lynxWood(boolean nutWood,int band) {return nutWood&&band<=LYNX_BAND;}
    /** The rule on the planet model: {@link MobSpawns#nutWoodColumn} AND the stand's band at most {@link #LYNX_BAND}, read as
     *  {@code TreeHollows.nutWood} reads it. This is the squirrel's own ground, so its prey is always there. */
    public static boolean lynxWoodColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        if(column.height()<=planet.config.seaLevel()) return false;
        if(Double.isFinite(column.water())&&column.water()>column.height()) return false;
        var region=planet.ecoregions().at(blockX,blockZ,column);
        return lynxWood(TreeHollows.nutWood(region),region.band());
    }
    /** The level-side form: the column rule plus room to stand, dry solid ground under it and a standing trunk within 8 (the sable's
     *  rule; at chunk generation only the spawn's own chunk is read). */
    public static boolean onLynxGround(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        if(!lynxWoodColumn(planet,pos.getX(),pos.getZ())) return false;
        return Trees.trunkNear(level,pos,8,6,level instanceof net.minecraft.server.level.WorldGenRegion)!=null;
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. Idempotent: a test that boots the registries and registers again must not hit
     *  the frozen registry. */
    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),LYNX);
        Registry.register(BuiltInRegistries.ITEM,id("lynx_spawn_egg"),LYNX_SPAWN_EGG);
        SpawnPlacements.register(LYNX,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Lynx::checkSpawnRules);
        // The egg is in the creative tab only once the animal is live (the install lists it), never before.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(LYNX_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(LYNX,Lynx.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory
     *  form). A dark animal adds nothing to any biome list. */
    static void registerSpawns() {
        if(!MoreFaunaContent.live(ID)) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,LYNX,WEIGHT,LEAST,MOST);
    }
}
