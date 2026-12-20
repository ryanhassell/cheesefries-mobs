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
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.TortoiseBurrow;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;

/** MORE FAUNA MF-B7 (design/more-fauna/desert_tortoise.md 4). The desert tortoise's entity type, spawn egg, registration, biome
 *  list, column rule and the reasons it is in its burrow. Called from {@link MoreFaunaContent} (one line under the animal's SLOT
 *  in each of its three methods).
 *
 *  <p>SPAWNING IS IN TWO LAYERS, as every animal here does it: the biome list is the coarse filter, behind
 *  {@link MoreFaunaContent#live} (a dark animal adds nothing to any biome list), and the real rule is {@link #scrubColumn}, the
 *  planet model's own fields at the column, read through {@link DesertTortoise#checkSpawnRules}. */
public final class DesertTortoiseContent {
    private DesertTortoiseContent() {}
    public static final String ID="desert_tortoise";
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    private static ResourceKey<Biome> ours(String path) {return ResourceKey.create(Registries.BIOME,id(path));}

    /** .28 wide, .25 tall (design 3); a creature, so it persists. */
    public static final EntityType<DesertTortoise> DESERT_TORTOISE=EntityType.Builder.of(DesertTortoise::new,MobCategory.CREATURE)
            .sized(DesertTortoise.WIDE,DesertTortoise.TALL).eyeHeight(DesertTortoise.EYES).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item DESERT_TORTOISE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id(ID+"_spawn_egg"))).spawns(DESERT_TORTOISE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn (rule S): weight 6, one or two. The vanilla lists keep at least half of their weight. */
    static final int WEIGHT=6,LEAST=1,MOST=2;
    /** The coarse filter, vanilla's: the desert, the savanna and the three badlands. The mod's stony desert is added by key. */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.DESERT,Biomes.SAVANNA,Biomes.BADLANDS,Biomes.WOODED_BADLANDS,
            Biomes.ERODED_BADLANDS);

    /** The land stock's row (design 4): most, at once, group. Day only. */
    public static final int STOCK_MOST=6,STOCK_AT_ONCE=3,STOCK_GROUP_MIN=1,STOCK_GROUP_MAX=2;

    // ---------------------------------------------------------------- the column rule

    /** The warm band and up: the lowest band a tortoise lives in. */
    public static final int WARMEST_BAND_LOW=3;

    /** PURE: warm dry scrub that is not a sand sea. {@code sunRock} is the lizard's own column rule (so the tenant is always there),
     *  {@code band} the {@link Ecoregions#band} of the thermal, {@code dunes} the hyperarid core or the gypsum dunes (no plants). */
    public static boolean scrub(boolean sunRock,int band,boolean dunes) {
        return sunRock&&band>=WARMEST_BAND_LOW&&!dunes;
    }
    /** {@link #scrub} on a hand-made column (a test's fake field). */
    public static boolean scrub(PlanetModel.Sample column,int sea,double thermal,double wetness,boolean dunes) {
        return scrub(MobSpawns.sunRock(column,sea,thermal,wetness),Ecoregions.band(thermal),dunes);
    }
    /** The rule on the planet model, cheapest clause first. */
    public static boolean scrubColumn(PlanetModel planet,int blockX,int blockZ) {
        if(!MobSpawns.sunRockColumn(planet,blockX,blockZ)) return false;
        int band=Ecoregions.band(MobSpawns.thermal(planet,blockX,blockZ));
        if(band<WARMEST_BAND_LOW) return false;
        boolean dunes=MobSpawns.landform(planet,MobSpawns.Landform.HYPERARID_DESERT,blockX,blockZ)
                ||MobSpawns.landform(planet,MobSpawns.Landform.GYPSUM_DUNES,blockX,blockZ);
        return scrub(true,band,dunes);
    }
    /** The level-side form: the column rule plus room to stand (air, air over it) and dry solid ground under it. */
    public static boolean inScrub(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return scrubColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- what it digs, what it eats, and why it is in

    /** What it will cut: the earth a burrower cuts ({@link DigBurrowGoal#earth}: soil, sand, clay) without gravel, which runs in. The
     *  blocks are named as well as the tags, so the rule reads the same where tags are not bound (the unit tests). */
    public static boolean diggable(BlockState state) {
        if(state.is(Blocks.GRAVEL)) return false;
        return DigBurrowGoal.earth(state)||state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)||state.is(Blocks.DIRT)||state.is(Blocks.COARSE_DIRT);
    }

    /** What a bite is worth (design 5): cactus flowers best, wildflowers, the small flowers, then dry and short grass; 0 for the
     *  rest. The ground is left as it was. */
    public static int forage(BlockState state) {
        if(state.is(Blocks.CACTUS_FLOWER)) return 4;
        if(state.is(Blocks.WILDFLOWERS)) return 3;
        if(state.is(Blocks.DANDELION)||state.is(Blocks.POPPY)||state.is(BlockTags.SMALL_FLOWERS)) return 2;
        if(state.is(Blocks.SHORT_DRY_GRASS)||state.is(Blocks.TALL_DRY_GRASS)||state.is(Blocks.SHORT_GRASS)) return 1;
        return 0;
    }

    /** The reason the animal should be in its burrow now (design 5), or null: the day clock, the LOCAL year phase, the band (read only
     *  inside the winter window, one column), the sky, and for a juvenile the Mind's fear. */
    public static TortoiseBurrow.Reason reasonFor(PathfinderMob mob,boolean inside) {
        var level=mob.level();
        long clock=level.getDefaultClockTime();
        var pos=mob.blockPosition();
        float phase=Seasons.localPhase(level,pos);
        int band=-1;
        if(phase>=TortoiseBurrow.BRUMATE_FROM&&phase<TortoiseBurrow.BRUMATE_TO) {
            var planet=MobSpawns.planet(level);
            if(planet!=null) band=Ecoregions.band(MobSpawns.thermal(planet,pos.getX(),pos.getZ()));
        }
        boolean exposed=inside||level.canSeeSky(pos);
        return TortoiseBurrow.reason(clock,phase,band,exposed,threatened(mob));
    }
    /** A juvenile with a threat within 6 that frightens it. */
    static boolean threatened(PathfinderMob mob) {
        if(!(mob instanceof net.minecraft.world.entity.AgeableMob baby)||!baby.isBaby()) return false;
        var mind=org.realisticworldgen.fabric.mob.Mind.of(mob);
        if(mind==null||mind.fear()<.3F) return false;
        var threat=mind.threat();
        return threat!=null&&threat.distanceToSqr(mob)<=36;
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls the hub again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),DESERT_TORTOISE);
        Registry.register(BuiltInRegistries.ITEM,id(ID+"_spawn_egg"),DESERT_TORTOISE_SPAWN_EGG);
        SpawnPlacements.register(DESERT_TORTOISE,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                DesertTortoise::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(DESERT_TORTOISE_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(DESERT_TORTOISE,DesertTortoise.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only), behind {@link MoreFaunaContent#live}. */
    static void registerSpawns() {
        if(!MoreFaunaContent.live(ID)) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES).or(BiomeSelectors.includeByKey(FaunaBiomes.STONY_DESERT)),
                MobCategory.CREATURE,DESERT_TORTOISE,WEIGHT,LEAST,MOST);
    }
}
