package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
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
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;

/** MORE FAUNA MF-B6 (design/more-fauna/snowshoe_hare.md 4). The snowshoe hare's entity type, spawn egg, registration, biome lists and
 *  column rule. Called from {@link MoreFaunaContent} under the hare's SLOT in each of its three hub methods.
 *
 *  <p>SPAWNING IS IN TWO LAYERS, as every animal here does it: the biome list below is the coarse filter (four taigas, never GROVE, whose
 *  creature list sits at its grandfathered cap: RUN2.md rule S, so the land stock row carries GROVE), and the real rule is
 *  {@link #hareWoodColumn}, the sable's boreal column, read through {@link SnowshoeHare#checkSpawnRules}. DARK until the install card
 *  lists the id in {@link MoreFaunaContent#LIVE}: the biome list, the stock row and the egg's creative-tab entry all wait for it. */
public final class SnowshoeHareContent {
    private SnowshoeHareContent() {}
    /** The animal's id (its registry path and its {@code FoodWeb} id's path). */
    public static final String ID="snowshoe_hare";
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .25 wide, .3 tall (page 3): a creature, so it persists. */
    public static final EntityType<SnowshoeHare> SNOWSHOE_HARE=EntityType.Builder.of(SnowshoeHare::new,MobCategory.CREATURE)
            .sized(.25F,.3F).eyeHeight(.26F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item SNOWSHOE_HARE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id(ID+"_spawn_egg"))).spawns(SNOWSHOE_HARE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn: weight 4, a lone hare or a pair. */
    public static final int WEIGHT=4,LEAST=1,MOST=2;
    /** The four taigas (GROVE by the stock row only: rule S). */
    public static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.TAIGA,Biomes.SNOWY_TAIGA,Biomes.OLD_GROWTH_PINE_TAIGA,
            Biomes.OLD_GROWTH_SPRUCE_TAIGA);

    /** The land stock's row (page 4): most 6, at once 3, group 1 to 2, spread 1, the near ring, any hour. */
    public static final int STOCK_MOST=6,STOCK_AT_ONCE=3,STOCK_GROUP_MIN=1,STOCK_GROUP_MAX=2,STOCK_SPREAD=1,
            STOCK_RING_MIN=16,STOCK_RING_MAX=32;

    // ---------------------------------------------------------------- the column rule

    /** The hare's country, pure: cold range country that is not tundra and not colder than the sable's limit (the boreal forest, not
     *  the arctic hare's tundra). */
    public static boolean hareWood(boolean coldRange,boolean tundra,double thermal) {return MobSpawns.sable(coldRange,tundra,thermal);}
    /** The rule on the planet model: the sable's boreal column. */
    public static boolean hareWoodColumn(PlanetModel planet,int blockX,int blockZ) {
        return hareWood(MobSpawns.coldRangeColumn(planet,blockX,blockZ),MobSpawns.tundraColumn(planet,blockX,blockZ),
                MobSpawns.thermal(planet,blockX,blockZ));
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls the hub again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),SNOWSHOE_HARE);
        Registry.register(BuiltInRegistries.ITEM,id(ID+"_spawn_egg"),SNOWSHOE_HARE_SPAWN_EGG);
        SpawnPlacements.register(SNOWSHOE_HARE,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                SnowshoeHare::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(SNOWSHOE_HARE_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(SNOWSHOE_HARE,SnowshoeHare.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only): the only {@code addSpawn}, behind {@code live}. */
    static void registerSpawns() {
        if(!MoreFaunaContent.live(ID)) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,SNOWSHOE_HARE,WEIGHT,LEAST,MOST);
    }
}
