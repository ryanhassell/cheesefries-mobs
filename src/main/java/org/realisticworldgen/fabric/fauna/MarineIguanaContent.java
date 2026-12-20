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
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.StockBudget;
import org.realisticworldgen.planet.Lithology;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.Sediment;
import org.realisticworldgen.planet.Shores;
import org.realisticworldgen.planet.Volcanoes;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** BIG FAUNA BF-B10 (1.0, 1.11, 2.5). The marine iguana's entity type, spawn egg, registration, biome list and column rule. Called from
 *  {@link BigFaunaContent} (one line in each of its three methods).
 *
 *  <p>SPAWNING IS IN TWO LAYERS: the biome list is the coarse filter (the stony shore and the mod's volcanic biomes), and the real rule is
 *  {@link #lavaShoreColumn}, read from the planet model at the column through {@link MarineIguana#checkSpawnRules}. The black lava coast of
 *  the real animal is missing from the world (D-B2, no new biomes), so the rule takes the volcanic shores and, since those are rare, any
 *  warm stony shore whose rock is dark ({@link #DARK_ROCK}). The rule is a pure decision over a {@link Field}, so a test runs it on a
 *  hand-made coast; the planet model is only one way to fill the field in ({@link #field}). */
public final class MarineIguanaContent {
    private MarineIguanaContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    private static ResourceKey<Biome> ours(String path) {return ResourceKey.create(Registries.BIOME,id(path));}

    /** .45 wide, .2 tall: the low-body floor of Z3 (1.0). A creature, so it persists. */
    public static final EntityType<MarineIguana> MARINE_IGUANA=EntityType.Builder.of(MarineIguana::new,MobCategory.CREATURE)
            .sized(MarineIguana.WIDE,MarineIguana.TALL).eyeHeight(MarineIguana.EYES).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("marine_iguana")));
    public static final Item MARINE_IGUANA_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("marine_iguana_spawn_egg"))).spawns(MARINE_IGUANA).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static final int WEIGHT=6,LEAST=2,MOST=4;
    /** The coarse filter: the stony shore, and the mod's volcano, caldera and obsidian-flow biomes (1.0). Never {@code lava_tubes}, a cave
     *  biome (PlanetSites, Ground.CAVE): the iguana lives on the open coast. The beach is left to the land stock (a black-sand beach is
     *  a beach biome, whose vanilla share is already past the half bound). */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.STONY_SHORE,ours("obsidian_flow"),ours("volcano"),ours("caldera"));

    /** The land stock's row: most, at once, group, spread, ring. The day only: it sleeps at night. */
    public static final int STOCK_MOST=4,STOCK_AT_ONCE=4,STOCK_GROUP_MIN=2,STOCK_GROUP_MAX=4;

    // ---------------------------------------------------------------- the column rule

    /** The strand: the shore ground 2 above the sea to 1 below (1.0 "strandColumn (2 above, 1 below)"). */
    public static final int ABOVE_SEA=2,BELOW_SEA=1;
    /** The sea's cool end for an iguana, on the climate table's own scale: "warm to temperate" (the model's temperate floor,
     *  {@link MobSpawns#ROCKY_COLDEST}); there is no warm end. */
    public static final double SEA_COOLEST=MobSpawns.ROCKY_COLDEST;
    /** A volcanic biome counts when it is within this far of the shore column, tested on a centre and two rings of eight. */
    public static final int VOLCANIC_NEAR=32;
    /** Weed (rocky seabed or reef kelp) must lie within this far of the shore, tested on two rings of eight. */
    /** BF-CENSUS-4 (user yes, 2026-11-10, from the census sweeps): was 16, now 48; the ring stays 17 reads (a centre and two rings of eight). */
    public static final int WEED_NEAR=48;
    /** The surface rock units that are dark: a stony shore of one of them counts as a lava coast (1.0). */
    public static final Set<Lithology.Unit> DARK_ROCK=Set.copyOf(EnumSet.of(Lithology.Unit.BASALT,Lithology.Unit.DOLERITE,
            Lithology.Unit.TUFF,Lithology.Unit.BRECCIA,Lithology.Unit.DEEPSLATE));

    /** What the rule reads of the world, per column: filled in from the planet model by {@link #field}, or by hand in a test. */
    public interface Field {
        /** The shore kind the R227 rule claims at the column. */
        Shores.Kind shore(int blockX,int blockZ);
        /** Ground within {@link #ABOVE_SEA} above to {@link #BELOW_SEA} below the sea. */
        boolean strand(int blockX,int blockZ);
        /** The column is in a cave biome (lava tubes): never. */
        boolean cave(int blockX,int blockZ);
        /** The sediment the column's ground is. */
        Sediment sediment(int blockX,int blockZ);
        /** The surface rock unit of the column. */
        Lithology.Unit surface(int blockX,int blockZ);
        /** The land's thermal at the column, on the model's scale. */
        double thermal(int blockX,int blockZ);
        /** A volcano, caldera or obsidian flow within {@link #VOLCANIC_NEAR}. */
        boolean volcanicNear(int blockX,int blockZ);
        /** Rocky seabed or reef kelp within {@link #WEED_NEAR}. */
        boolean weedNear(int blockX,int blockZ);
    }

    /** The rule, pure over a field: a shore (beach or stony) on the strand, in a warm to temperate sea, that is either volcanic (volcanic
     *  sediment, or a volcanic biome near) or a stony shore of dark rock, with weed in reach, and never a cave biome. Cheapest tests
     *  first. */
    public static boolean lavaShoreColumn(Field field,int blockX,int blockZ) {
        var kind=field.shore(blockX,blockZ);
        if(!shoreKind(kind)) return false;
        if(field.cave(blockX,blockZ)||!field.strand(blockX,blockZ)) return false;
        if(!warmEnough(field,blockX,blockZ)) return false;
        return volcanic(field,kind,blockX,blockZ)&&field.weedNear(blockX,blockZ);
    }
    // The rule's clauses, one each, shared by the rule above and by the census (BF-CENSUS-2).
    static boolean shoreKind(Shores.Kind kind) {return kind==Shores.Kind.BEACH||kind==Shores.Kind.STONY_SHORE;}
    static boolean warmEnough(Field field,int blockX,int blockZ) {return field.thermal(blockX,blockZ)>=SEA_COOLEST;}
    static boolean darkStony(Field field,Shores.Kind kind,int blockX,int blockZ) {
        return kind==Shores.Kind.STONY_SHORE&&DARK_ROCK.contains(field.surface(blockX,blockZ));
    }
    static boolean volcanic(Field field,Shores.Kind kind,int blockX,int blockZ) {
        return darkStony(field,kind,blockX,blockZ)||field.sediment(blockX,blockZ)==Sediment.VOLCANIC||field.volcanicNear(blockX,blockZ);
    }
    /** Census: every clause of {@link #lavaShoreColumn} on its own, in the order of {@link #CLAUSES}. The rule is
     *  shore && strand && thermal && (darkStony || volcSediment || volcNear) && weed. */
    static final String[] CLAUSES={"shore","strand","thermal","darkStony","volcSediment","volcNear","weed"};
    static boolean[] clauses(PlanetModel planet,int blockX,int blockZ) {
        var field=field(planet);
        var kind=field.shore(blockX,blockZ);
        return new boolean[] {shoreKind(kind),!field.cave(blockX,blockZ)&&field.strand(blockX,blockZ),warmEnough(field,blockX,blockZ),
                darkStony(field,kind,blockX,blockZ),field.sediment(blockX,blockZ)==Sediment.VOLCANIC,field.volcanicNear(blockX,blockZ),
                field.weedNear(blockX,blockZ)};
    }
    /** The rule on the planet model (a land-stock domain). */
    public static boolean lavaShoreColumn(PlanetModel planet,int blockX,int blockZ) {
        return lavaShoreColumn(field(planet),blockX,blockZ);
    }
    /** The same rule with the weed reach passed in (BF-CENSUS-3: the rule above reads the field of {@link #WEED_NEAR}). */
    static boolean lavaShoreColumn(PlanetModel planet,int blockX,int blockZ,int weedReach) {
        return lavaShoreColumn(field(planet,weedReach),blockX,blockZ);
    }

    /** Offsets of a centre and two rings of eight, at half and at the whole of the reach (volcanic 16 and 32; weed 24 and 48). */
    private static final int[][] NEAR=ring(VOLCANIC_NEAR);
    private static final int[][] WEED=ring(WEED_NEAR);
    private static int[][] ring(int reach) {
        var out=new int[17][2];
        int n=1;
        for(int k=0;k<8;k++) {
            double a=k*Math.PI/4;
            out[n++]=new int[]{(int)Math.round(Math.cos(a)*reach/2.0),(int)Math.round(Math.sin(a)*reach/2.0)};
            out[n++]=new int[]{(int)Math.round(Math.cos(a)*reach),(int)Math.round(Math.sin(a)*reach)};
        }
        return out;
    }
    /** The planet model read as a field. */
    public static Field field(PlanetModel planet) {return field(planet,WEED);}
    /** The planet model read as a field whose weed reach is {@code weedReach} (BF-CENSUS-3). */
    static Field field(PlanetModel planet,int weedReach) {return field(planet,ring(weedReach));}
    private static Field field(PlanetModel planet,int[][] weedRing) {
        return new Field() {
            @Override public Shores.Kind shore(int x,int z) {return MobSpawns.shore(planet,x,z);}
            @Override public boolean strand(int x,int z) {return MobSpawns.strandColumn(planet,x,z,ABOVE_SEA,BELOW_SEA);}
            /** A surface column is never in the lava tubes (a cave biome under the ground); the rule still refuses one if a field says so. */
            @Override public boolean cave(int x,int z) {return false;}
            @Override public Sediment sediment(int x,int z) {return planet.column(x,z).sediment();}
            @Override public Lithology.Unit surface(int x,int z) {return planet.lithology.unit(x,z,planet.column(x,z).height());}
            @Override public double thermal(int x,int z) {return MobSpawns.thermal(planet,x,z);}
            @Override public boolean volcanicNear(int x,int z) {
                boolean volcanoes=!planet.volcanoes.edifices().isEmpty(),flows=!planet.obsidianFlows().flows().isEmpty();
                if(!volcanoes&&!flows) return false;
                for(int[] o:NEAR) {
                    int bx=x+o[0],bz=z+o[1];
                    if(volcanoes&&planet.volcanoes.reaches(planet.grid.cellAt(bx,bz))
                            &&planet.volcanoes.claim(bx,bz)!=Volcanoes.Claim.NONE) return true;
                    if(flows&&planet.obsidianFlows().claims(bx,(int)Math.floor(planet.column(bx,bz).height()),bz)) return true;
                }
                return false;
            }
            @Override public boolean weedNear(int x,int z) {
                for(int[] o:weedRing) {
                    int bx=x+o[0],bz=z+o[1];
                    if(MobSpawns.rockySeabedColumn(planet,bx,bz)||MobSpawns.reefKelpColumn(planet,bx,bz)) return true;
                }
                return false;
            }
        };
    }

    /** The ground it is put down on: the bask stones (1.11) or any shore ground ({@link MobSpawns#shoreGround}). */
    public static boolean spawnFloor(BlockState state) {return IguanaBaskGoal.baskRock(state)||MobSpawns.shoreGround(state);}
    /** The level-side form: free air over a floor it can stand on, and the column rule. */
    public static boolean onLavaShore(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!spawnFloor(level.getBlockState(pos.below()))) return false;
        return lavaShoreColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link BigFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls BigFaunaContent.register() again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("marine_iguana"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("marine_iguana"),MARINE_IGUANA);
        Registry.register(BuiltInRegistries.ITEM,id("marine_iguana_spawn_egg"),MARINE_IGUANA_SPAWN_EGG);
        SpawnPlacements.register(MARINE_IGUANA,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,MarineIguana::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MARINE_IGUANA_SPAWN_EGG));
        // One small-land pool: the land stock's iguanas, at most STOCK_MOST of them near one player.
    }
    /** Called from {@link BigFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(MARINE_IGUANA,MarineIguana.createAttributes());
    }
    /** Called from {@link BigFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form). */
    static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,MARINE_IGUANA,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData iguanaSpawnerData() {
        return new MobSpawnSettings.SpawnerData(MARINE_IGUANA,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
