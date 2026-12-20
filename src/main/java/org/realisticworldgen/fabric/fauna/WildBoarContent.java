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
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.FoodRules;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.Trees;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;

/** MORE FAUNA MF-B2 (design/more-fauna/wild_boar.md 4, 5, 7). The wild boar's entity type, spawn egg, truffle, registration, biome list and
 *  column rule. Called from {@link MoreFaunaContent} (one line under the boar's SLOT in each of the three hub methods).
 *
 *  <p>NOTHING HERE TURNS THE BOAR ON. The type, the egg and the truffle are registered (a registry is not a world), but its {@code addSpawn}
 *  is behind {@link MoreFaunaContent#live} and its land-stock row is gated by {@code LandStock}, so a player meets none until the install
 *  card (MF-I2) lists {@code wild_boar} in {@code MoreFaunaContent.LIVE}.
 *
 *  <p>SPAWNING IS IN TWO LAYERS: the biome list is the coarse filter and the real rule is {@link #boarWoodColumn} on the planet model's own
 *  fields. RUN1 rule S: no run-1 animal adds chunk-generation weight to forest, flower forest, birch forest, old growth birch forest, dark
 *  forest or swamp (grandfathered at their cap), and the cherry grove is capped at 8 as well, so the list is the dappled forest alone and
 *  the stock row carries the animal into every other wood. */
public final class WildBoarContent {
    private WildBoarContent() {}
    public static final String ID="wild_boar";
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .7 wide and .85 tall: a dog-sized quadruped under a block (the sow is the same type at {@code Attributes.SCALE} .88). */
    public static final EntityType<WildBoar> WILD_BOAR=EntityType.Builder.of(WildBoar::new,MobCategory.CREATURE)
            .sized(WildBoar.WIDE,WildBoar.TALL).eyeHeight(WildBoar.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item WILD_BOAR_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("wild_boar_spawn_egg"))).spawns(WILD_BOAR).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The truffle (spec 7): a food, nutrition 3 and saturation modifier .8, and the boar's breeding food. Its art is MF-A2 / MF-I2. */
    public static final Item TRUFFLE=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("truffle")))
            .food(FoodRules.plain(3, .8F)));

    // ---------------------------------------------------------------- spawn

    /** The biome spawn: a sounder of 3 to 5, weight 4, on the dappled forest alone (rule S). */
    static final int WEIGHT=4,LEAST=3,MOST=5;
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.DAPPLED_FOREST);

    /** The land stock's row: most, at once, group, spread (blocks), the FAR ring. Asserted in {@code WildBoarBehaviourTests}. */
    public static final int STOCK_MOST=6,STOCK_AT_ONCE=6,STOCK_GROUP_MIN=3,STOCK_GROUP_MAX=6,STOCK_SPREAD=6;

    // ---------------------------------------------------------------- the column rule

    /** The zones of the cool and warm broadleaf woods and their swamp, and the riparian corridor in the middle bands. */
    public static boolean boarZone(Ecoregions.Zone zone,int band) {
        return switch(zone) {
            case COOL_WOODLAND,COOL_FOREST,COOL_OLD_GROWTH,WARM_FOREST,WARM_SWAMP->true;
            case RIPARIAN->band==2||band==3;
            default->false;
        };
    }
    /** Land above the sea and not under a lake or river: the column's ground against the sea level and its water surface (NaN or
     *  infinite = no water). */
    public static boolean dry(double ground,double seaLevel,double water) {
        return ground>seaLevel&&!(Double.isFinite(water)&&water>ground);
    }
    /** The boar's country on the planet model: dry land above the sea, in a boar zone. One column read, as {@code TreeHollows.nutWood}. */
    public static boolean boarWoodColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        if(!dry(column.height(),planet.config.seaLevel(),column.water())) return false;
        var region=planet.ecoregions().at(blockX,blockZ,column);
        return boarZone(region.zone(),region.band());
    }
    /** The level form: standing room, dry ground under it, and the column rule. Reads in its own chunk only. */
    public static boolean onBoarGround(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return boarWoodColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- the truffle

    /** One dig in this many, under the right tree, turns up a truffle. */
    public static final int TRUFFLE_ONE_IN=3;
    /** How far from the dig a host tree may stand, and how far above or below the dig its log may be. */
    public static final int HOST_RADIUS=5,HOST_BAND=3;

    /** The host trees of the truffle: oak, dark oak, birch and pale oak. Never spruce, never any other wood. */
    public static boolean truffleHost(BlockState log) {
        return log.is(Blocks.OAK_LOG)||log.is(Blocks.DARK_OAK_LOG)||log.is(Blocks.BIRCH_LOG)||log.is(Blocks.PALE_OAK_LOG);
    }
    /** THE PURE TRUFFLE RULE, asked once per finished dig. True when this boar has not found one today ({@code day} past
     *  {@code lastFindDay}), the nearest trunk within {@link #HOST_RADIUS} is a host tree, and the one-in-{@link #TRUFFLE_ONE_IN} roll
     *  comes up. The roll is spent only when the cap and the tree both allow it. */
    public static boolean truffleAt(BlockGetter level,BlockPos dug,RandomSource random,long day,long lastFindDay) {
        if(day<=lastFindDay) return false;
        var trunk=Trees.trunkNear(level,dug,HOST_RADIUS,HOST_BAND);
        if(trunk==null||!truffleHost(level.getBlockState(trunk))) return false;
        return random.nextInt(TRUFFLE_ONE_IN)==0;
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then registers again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),WILD_BOAR);
        Registry.register(BuiltInRegistries.ITEM,id("wild_boar_spawn_egg"),WILD_BOAR_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("truffle"),TRUFFLE);
        SpawnPlacements.register(WILD_BOAR,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,WildBoar::checkSpawnRules);
        // Its own churned and rich earth are natural ground for NaturalSite, or the trail would refuse to continue itself.
        NaturalSite.allow(state->state.is(WorldgenContent.CHURNED_EARTH)||state.is(WorldgenContent.RICH_EARTH));
        // The egg is a creative-tab entry once the animal is on (the install card lists it live).
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(WILD_BOAR_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(WILD_BOAR,WildBoar.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only): the only {@code addSpawn} of the boar, dark until live. */
    static void registerSpawns() {
        if(!MoreFaunaContent.live(ID)) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,WILD_BOAR,WEIGHT,LEAST,MOST);
    }
}
