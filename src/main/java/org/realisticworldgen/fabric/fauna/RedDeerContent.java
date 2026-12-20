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
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.BearDenContent;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.TreeHollows;
import org.realisticworldgen.planet.Ecoregions;

import java.util.List;

/** MORE FAUNA MF-B1 (red_deer.md 4). The red deer's entity type, spawn egg, registration, biome list and column rule. Called from
 *  {@link MoreFaunaContent} (one line under the {@code red_deer} SLOT in each of its three methods).
 *
 *  <p>SPAWNING IS IN TWO LAYERS, as every animal here does it: the biome list below is the coarse filter (chunk generation, three
 *  open woods only: RUN1.md rule S keeps the six grandfathered woods at their cap), and the real rule is {@link #redDeerColumn},
 *  read from the planet model's own fields at the column, which the land stock ({@code LandStock}'s "red deer" row) and
 *  {@link RedDeer#checkSpawnRules} both use. The animal is DARK until its install card lists it in {@link MoreFaunaContent#LIVE}:
 *  the biome entry, the stock row and the egg's tab entry all wait for {@link MoreFaunaContent#live}. */
public final class RedDeerContent {
    private RedDeerContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    /** The id the hubs and the stock use. */
    public static final String ID="red_deer";

    /** .9 wide, 1.7 tall: a stag's head at rest (27 units = 1.69 m); a hind is the same rig at {@link RedDeer#HIND_SCALE}. */
    public static final EntityType<RedDeer> RED_DEER=EntityType.Builder.of(RedDeer::new,MobCategory.CREATURE)
            .sized(RedDeer.WIDE,RedDeer.TALL).eyeHeight(RedDeer.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item RED_DEER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("red_deer_spawn_egg"))).spawns(RED_DEER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn: weight 4, groups of 2 to 4 (red_deer.md 4). */
    static final int WEIGHT=4,LEAST=2,MOST=4;
    /** The coarse filter: the open woods RUN1.md rule S leaves. FOREST, FLOWER_FOREST, BIRCH_FOREST, OLD_GROWTH_BIRCH_FOREST and
     *  DARK_FOREST are grandfathered at their cap, and CHERRY_GROVE is already below half of vanilla's (7 of 15 with the mod's 8):
     *  any new weight there is a breach, so the stock row covers them and CHERRY_GROVE is dropped from this list (the card's
     *  rule: a list that breaks the half bound on the tip leaves the {@code addSpawn}, the cap is never raised). */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.DAPPLED_FOREST,Biomes.WINDSWEPT_FOREST);

    /** The land stock's row (red_deer.md 4): most, at once, group, spread, ring (FLOCK_SPREAD, FAR). */
    public static final int STOCK_MOST=8,STOCK_AT_ONCE=6,STOCK_GROUP_MIN=3,STOCK_GROUP_MAX=6;

    // ---------------------------------------------------------------- the column rule

    /** The cool and warm temperate woods and open woodland; never the boreal band (the moose's, BIG-FAUNA 1.3). */
    public static boolean redDeerColumn(PlanetModel planet,int x,int z) {
        var column=planet.column(x,z);
        return country(column.height(),planet.config.seaLevel(),column.water(),planet.ecoregions().at(x,z,column));
    }
    /** The rule on what the column says, pure: dry land above the sea in a deer wood. {@code water} is the column's water surface
     *  (not finite when there is none). */
    public static boolean country(double height,double seaLevel,double water,Ecoregions.Region stand) {
        if(height<=seaLevel) return false;
        if(Double.isFinite(water)&&water>height) return false;
        return deerWood(stand);
    }
    /** The rule on a stand already read: a forest or montane wood in band 2 or 3, or open cool woodland (position 2 of band 2,
     *  which {@code Zone.forest()} does not count). */
    public static boolean deerWood(Ecoregions.Region r) {
        return TreeHollows.nutWood(r)&&r.band()>=2
                ||r.zone()==Ecoregions.Zone.COOL_WOODLAND;
    }
    /** The level form: the column rule plus standing room and dry solid ground under it (the {@code MobSpawns.inNutWood} pattern). */
    public static boolean inDeerWood(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return redDeerColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- registration

    private static boolean allowed;
    /** Called from {@link MoreFaunaContent#register()}. */
    public static void register() {
        // Idempotent: a test that boots the registries and then calls the hub again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),RED_DEER);
        Registry.register(BuiltInRegistries.ITEM,id("red_deer_spawn_egg"),RED_DEER_SPAWN_EGG);
        SpawnPlacements.register(RED_DEER,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,RedDeer::checkSpawnRules);
        // The egg waits for the install: a dark animal has no tab entry.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(RED_DEER_SPAWN_EGG);
        });
        // A shed lying in a wood is a natural block: sheds beside each other do not make a site "built".
        if(!allowed) {
            allowed=true;
            NaturalSite.allow(state->state.is(BearDenContent.ANTLER_SHED));
        }
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(RED_DEER,RedDeer.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory
     *  form). Behind {@link MoreFaunaContent#live}: a dark animal adds nothing to any biome list. */
    public static void registerSpawns() {
        if(!MoreFaunaContent.live(ID)) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,RED_DEER,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData deerSpawnerData() {
        return new MobSpawnSettings.SpawnerData(RED_DEER,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
