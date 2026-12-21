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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.Freezing;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.RiverFlowLaw.SpeedClass;

import java.util.List;
import java.util.function.BooleanSupplier;

public final class ManateeContent {
    private ManateeContent() {}
    public static final String ID="manatee";
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** A three-block animal as wide as a dolphin: 0.95 wide (it passes a one-block gap, mangrove roots too) and 0.8 tall (the back
     *  at rest). A water creature, like the dolphin and the squid. */
    public static final EntityType<Manatee> MANATEE=EntityType.Builder.of(Manatee::new,MobCategory.WATER_CREATURE)
            .sized(Manatee.WIDE,Manatee.TALL).eyeHeight(Manatee.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item MANATEE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("manatee_spawn_egg"))).spawns(MANATEE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    // ---------------------------------------------------------------- the spawn rows

    /** One biome row of the natural spawner: the biome, its WATER_CREATURE weight, and the group (1 to 2). */
    public record Row(ResourceKey<Biome> biome,int weight,int least,int most) {}
    /** The five rows: the coarse list. Weights are never more than vanilla's own WATER_CREATURE weight in the same list where it has
     *  one (the river's squid 2, the warm sea's squid 10, the lukewarm sea's squid 10); the swamp and the mangrove swamp have no
     *  WATER_CREATURE spawn in vanilla at all, so there is nothing of vanilla's to outweigh. */
    public static final List<Row> ROWS=List.of(
            new Row(Biomes.RIVER,2,1,2),new Row(Biomes.SWAMP,2,1,2),new Row(Biomes.MANGROVE_SWAMP,3,1,2),
            new Row(Biomes.WARM_OCEAN,2,1,2),new Row(Biomes.LUKEWARM_OCEAN,2,1,2));
    /** The rows to add: none while the animal is dark (an install card turns it on). */
    public static List<Row> spawnRows(boolean live) {return live?ROWS:List.of();}

    // ---------------------------------------------------------------- the column rule

    /** A river mouth or lagoon is at most this many blocks over the sea; a manatee's water is at least {@link #LEAST} deep. */
    public static final double MOUTH_RISE=3;
    public static final int LEAST=2,MOST=8;
    /** How far a river mouth may lie from warm seagrass shallows (blocks), and how close a delta must be to the plain's presence bar. */
    public static final int MOUTH_REACH=24;
    public static final double DELTA_PRESENCE=.5;

    /** The top of the water a column carries: a river channel's own surface where one runs, a standing lake's surface above the
     *  sea, otherwise the sea. */
    static double surface(PlanetModel.Sample column,int sea) {
        if(column.channelDistance()<MobSpawns.CHANNEL_MARGIN&&Double.isFinite(column.riverWater())) return column.riverWater();
        if(Double.isFinite(column.water())&&column.water()>sea+.01) return column.water();
        return sea;
    }
    /** Water over the ground at a column, in blocks (0 when dry). */
    static double depth(PlanetModel.Sample column,int sea) {
        return Math.max(0,surface(column,sea)-column.height());
    }

    /** THE RULE, pure. Warm enough (thermal at least the archerfish's brackish bar, and unfrozen), AND one of:
     *  <ul><li>a river mouth: a channel's water at most {@link #MOUTH_RISE} over the sea and {@link #LEAST} deep;</li>
     *  <li>a coastal lagoon: standing water at most {@link #MOUTH_RISE} over the sea and {@link #LEAST} deep;</li>
     *  <li>a mangrove with {@link #LEAST} of water;</li>
     *  <li>a delta ({@code deltaPresence} over {@link #DELTA_PRESENCE}) with {@link #LEAST} of water;</li>
     *  <li>warm seagrass shallows ({@link MobSpawns#seagrass}, no deeper than {@link #MOST}) within a mouth's reach: the ring is
     *  asked, through {@code mouthNear}, only after the column itself passes.</li></ul> */
    public static boolean manatee(PlanetModel.Sample column,int sea,double thermal,boolean mangrove,double deltaPresence,
                                  BooleanSupplier mouthNear) {
        if(thermal<MobSpawns.BRACKISH_COLDEST||column.temperature()<=Freezing.MOVING_WATER) return false;
        double ground=column.height();
        // a river mouth, read in the water: the channel's own surface within a few blocks of the sea
        if(column.channelDistance()<MobSpawns.CHANNEL_MARGIN&&Double.isFinite(column.riverWater())
                &&column.riverWater()-sea<=MOUTH_RISE&&column.riverWater()-ground>=LEAST) return true;
        // a coastal lagoon: a standing surface a few blocks over the sea
        if(Double.isFinite(column.water())&&column.water()>sea+.01&&column.water()-sea<=MOUTH_RISE
                &&column.water()-ground>=LEAST) return true;
        if(mangrove&&depth(column,sea)>=LEAST) return true;
        if(deltaPresence>DELTA_PRESENCE&&depth(column,sea)>=LEAST&&surface(column,sea)-sea<=MOUTH_RISE) return true;
        double seaDepth=sea-ground;
        return MobSpawns.seagrass(seaDepth,thermal)&&seaDepth<=MOST&&mouthNear.getAsBoolean();
    }
    /** {@link #manatee} without a delta (the shape the card names). */
    public static boolean manatee(PlanetModel.Sample column,int sea,double thermal,boolean mangrove,boolean mouthNear) {
        return manatee(column,sea,thermal,mangrove,0,()->mouthNear);
    }
    /** The rule on the planet model at a block column. */
    public static boolean manateeColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        int sea=planet.config.seaLevel();
        double thermal=MobSpawns.thermal(planet,blockX,blockZ);
        var at=planet.grid.facePoint(blockX,blockZ);
        var place=planet.deltas.place(at.face(),(at.u()+1)*planet.grid.n*.5-.5,(at.v()+1)*planet.grid.n*.5-.5);
        return manatee(column,sea,thermal,MobSpawns.inMangrove(planet,blockX,blockZ),place==null?0:place.presence(),
                ()->MobSpawns.mouthWithin(planet,blockX,blockZ,MOUTH_REACH));
    }

    /** How far from the spawn cell the seagrass is looked for, and how many blocks below it (the bed of a column the manatee swims
     *  over). */
    public static final int SEAGRASS_REACH=2,SEAGRASS_BELOW=3,SEAGRASS_ABOVE=1;
    /** The level-side form, for a natural spawn: water 2 to 8 deep, out of a rapid, in the column rule, with seagrass near. */
    public static boolean spawnable(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getFluidState(pos).is(FluidTags.WATER)) return false;
        if(!SmallFaunaStock.Rules.depthIn(level,pos,LEAST,MOST)) return false;
        if(!SmallFaunaStock.Rules.flowBelow(level,pos,SpeedClass.RUN)) return false;
        if(!manateeColumn(planet,pos.getX(),pos.getZ())) return false;
        return seagrassNear(level,pos);
    }
    /** Seagrass or tall seagrass in the small box the seahorse's meadow uses (reach 2), taken down to the bed under a swimmer. */
    public static boolean seagrassNear(LevelAccessor level,BlockPos pos) {
        var m=new BlockPos.MutableBlockPos();
        for(int dx=-SEAGRASS_REACH;dx<=SEAGRASS_REACH;dx++) for(int dz=-SEAGRASS_REACH;dz<=SEAGRASS_REACH;dz++) {
            // The meadow can cross a chunk edge. Only count forage in loaded columns.
            if(!level.hasChunkAt(m.setWithOffset(pos,dx,0,dz))) continue;
            for(int dy=-SEAGRASS_BELOW;dy<=SEAGRASS_ABOVE;dy++) {
                var s=level.getBlockState(m.setY(pos.getY()+dy));
                if(s.is(Blocks.SEAGRASS)||s.is(Blocks.TALL_SEAGRASS)) return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. */
    public static void register() {
        // Idempotent: a test that boots the registries and then registers again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),MANATEE);
        Registry.register(BuiltInRegistries.ITEM,id("manatee_spawn_egg"),MANATEE_SPAWN_EGG);
        SpawnPlacements.register(MANATEE,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Manatee::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(MANATEE_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}: the attributes. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(MANATEE,Manatee.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory
     *  form). Behind {@link MoreFaunaContent#live}: a dark animal adds nothing to any biome list. */
    public static void registerSpawns() {
        for(var row:spawnRows(MoreFaunaContent.live(ID)))
            BiomeModifications.addSpawn(BiomeSelectors.includeByKey(row.biome()),MobCategory.WATER_CREATURE,MANATEE,
                    row.weight(),row.least(),row.most());
    }
}
