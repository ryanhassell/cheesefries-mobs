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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootTable;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.Paramos;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** MORE FAUNA MF-B10 (design/more-fauna/vicuna.md 4 and 5). The vicuna's entity type, spawn egg, registration, the PARAMO biome entry,
 *  the puna column rule and the family's lookout rules. Called from {@link MoreFaunaContent} (one line under the vicuna's SLOT in
 *  each of its three hub methods).
 *
 *  <p>The animal is DARK until its install card lists {@code "vicuna"} in {@link MoreFaunaContent#LIVE}: the biome entry and the
 *  creative-tab egg wait on {@link MoreFaunaContent#live(String)} and the stock row ({@code LandStock}) gates itself. */
public final class VicunaContent {
    private VicunaContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    private static ResourceKey<Biome> ours(String path) {return ResourceKey.create(Registries.BIOME,id(path));}

    /** .7 wide, 1.35 tall (page 3). A creature, so it persists. */
    public static final EntityType<Vicuna> VICUNA=EntityType.Builder.of(Vicuna::new,MobCategory.CREATURE)
            .sized(Vicuna.WIDE,Vicuna.TALL).eyeHeight(Vicuna.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("vicuna")));
    public static final Item VICUNA_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("vicuna_spawn_egg"))).spawns(VICUNA).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** The shearing table: {@code data/realistic_worldgen/loot_table/shearing/vicuna.json}, brown wool 1 to 2. */
    public static final ResourceKey<LootTable> SHEARING=ResourceKey.create(Registries.LOOT_TABLE,id("shearing/vicuna"));

    /** The biome spawn (page 4): weight 10, 3 to 6, in the paramo only (a mod biome with no vanilla list; meadow and the windswept
     *  gravelly hills get vicunas through the land stock's row). */
    static final int WEIGHT=10,LEAST=3,MOST=6;
    static final List<ResourceKey<Biome>> BIOMES=List.of(ours("paramo"));

    // ---------------------------------------------------------------- the column rule

    /** The puna, pure and lazy (the cheapest read first, and a read is not made once the answer is known): a paramo column is enough;
     *  else a column the paramo could stand on ({@code candidate}: dry land over the sea, off every channel and wetland) in the
     *  MONTANE_SCRUB or MONTANE_SNOW step, warm (band 3 or 4), and open ground (relief under the crags'). */
    public static boolean puna(BooleanSupplier paramo,BooleanSupplier candidate,Supplier<Ecoregions.Region> region,DoubleSupplier relief) {
        if(paramo.getAsBoolean()) return true;
        if(!candidate.getAsBoolean()) return false;
        var r=region.get();
        if(r.zone()!=Ecoregions.Zone.MONTANE_SCRUB&&r.zone()!=Ecoregions.Zone.MONTANE_SNOW) return false;
        if(r.band()<3) return false;
        return relief.getAsDouble()<MobSpawns.CRAG_RELIEF;
    }
    /** The rule on the planet model: a paramo column, or the warm-band montane meadow that is open ground. */
    public static boolean punaColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        var paramos=Paramos.of(planet);
        return puna(()->paramos.paramo(column,blockX,blockZ),()->paramos.candidate(column),
                ()->planet.ecoregions().at(blockX,blockZ,column),()->planet.relief(planet.grid.cellAt(blockX,blockZ)));
    }
    /** LF2-G0. THE COLD PUNA (the yak's plateau, without the gale steppe): {@link #puna}'s own montane clauses with the band clause FLIPPED. A
     *  column the paramo could stand on, in the MONTANE_SCRUB or MONTANE_SNOW step, in a band UNDER 3 (the vicuna refuses it), on open
     *  ground (relief under the crags'). The two meet only at the seam: no column is both. */
    public static boolean coldPuna(BooleanSupplier candidate,Supplier<Ecoregions.Region> region,DoubleSupplier relief) {
        if(!candidate.getAsBoolean()) return false;
        var r=region.get();
        if(r.zone()!=Ecoregions.Zone.MONTANE_SCRUB&&r.zone()!=Ecoregions.Zone.MONTANE_SNOW) return false;
        if(r.band()>=3) return false;
        return relief.getAsDouble()<MobSpawns.CRAG_RELIEF;
    }
    public static boolean coldPunaColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        var paramos=Paramos.of(planet);
        return coldPuna(()->paramos.candidate(column),()->planet.ecoregions().at(blockX,blockZ,column),
                ()->planet.relief(planet.grid.cellAt(blockX,blockZ)));
    }
    /** The floors it is put down on: grass, dirt, coarse dirt, gravel, sand or snow (never water, peat or a bog block). */
    public static boolean floor(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.DIRT)||state.is(Blocks.COARSE_DIRT)||state.is(Blocks.GRAVEL)
                ||state.is(Blocks.SAND)||state.is(Blocks.SNOW_BLOCK);
    }
    /** The level-side form: open sky, room to stand, one of the floors, and the column rule. */
    public static boolean onPunaGround(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&openGround(level,pos)&&punaColumn(planet,pos.getX(),pos.getZ());
    }
    /** Vanilla mountain biomes replace the puna column, but require the same open ground. */
    static boolean openGround(LevelAccessor level,BlockPos pos) {
        var feet=level.getBlockState(pos);
        // Snowy slopes normally put one collision-free snow layer in the spawn cell.
        if(!feet.isAir()&&!(feet.is(Blocks.SNOW)&&feet.getValue(SnowLayerBlock.LAYERS)==1
                &&MobSpawns.planet(level)==null&&level.getBiome(pos).is(Biomes.SNOWY_SLOPES))) return false;
        if(!level.getBlockState(pos.above()).isAir()||!level.canSeeSky(pos)) return false;
        var under=level.getBlockState(pos.below());
        return floor(under)&&under.getFluidState().isEmpty();
    }

    // ---------------------------------------------------------------- the family's lookout

    /** The vicuna's rules for MF-G0's {@link SentinelGoal} (page 5): only the leader (a grown male); the post is the family's one,
     *  anchored on a {@link Vicuna#ANCHOR_GRID} grid; a rise within 8; a shift of 600 to 1200 ticks re-picked every 200 and no rest;
     *  no lookout of its own (the Mind's last look); the call at fear .6; the ALARM pose for 20 ticks; one call about a threat in 60
     *  ticks and never sooner. */
    public static final SentinelGoal.Rules SENTINEL=new SentinelGoal.Rules(LooseSpots.POST,Vicuna::anchorOf,
            m->m instanceof Vicuna v&&v.leads(),Vicuna.RISE_LOOK,Vicuna::standable,600,1200,200,0,null,.6F,20,60,0);

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls the hub again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("vicuna"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("vicuna"),VICUNA);
        Registry.register(BuiltInRegistries.ITEM,id("vicuna_spawn_egg"),VICUNA_SPAWN_EGG);
        SpawnPlacements.register(VICUNA,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Vicuna::checkSpawnRules);
        // The egg is in the creative tab only once the animal is live (its install card).
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live("vicuna")) entries.accept(VICUNA_SPAWN_EGG);
        });
        // No pool of its own in StockBudget: its stocked bodies are counted inside the land stock's HEAVY pool (LandStock.CEILING).
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(VICUNA,Vicuna.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form).
     *  Nothing is added to any biome list while the animal is dark. */
    static void registerSpawns() {
        if(!MoreFaunaContent.live("vicuna")) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,VICUNA,WEIGHT,LEAST,MOST);
    }
}
