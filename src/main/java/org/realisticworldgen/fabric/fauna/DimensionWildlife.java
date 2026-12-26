package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

/** The End and Nether have their own residents and surfaces. They use the same
 * ordinary category rolls as the Overworld, without a separate stocking pass. */
public final class DimensionWildlife {
    private DimensionWildlife() {}

    static final Map<String,BiomeResidents.Habitat> NETHER=BiomeResidents.load("nether-habitats.json");
    static final Map<String,BiomeResidents.Habitat> END=BiomeResidents.load("end-habitats.json");
    private record Resident(OuterFaunaContent.Species species,SpawnerData data) {
        boolean belongs(ResourceKey<Level> dimension,BiomeResidents.Habitat habitat) {
            return species.nether==(dimension==Level.NETHER)&&habitat.species().contains(species.path);
        }
    }
    private static final Map<EntityType<?>,Resident> TYPES=new LinkedHashMap<>();

    static void install() {
        for(var species:OuterFaunaContent.Species.values()) {
            if(species.type().getCategory()!=MobCategory.AMBIENT)
                throw new IllegalStateException("Wrong dimension wildlife category for "+species.path);
            TYPES.put(species.type(),new Resident(species,new SpawnerData(species.type(),ConstantInt.of(1))));
        }
    }

    static boolean managed(EntityType<?> type) {return TYPES.containsKey(type);}

    private static BiomeResidents.Habitat habitat(ResourceKey<Level> dimension,ServerLevelAccessor level,BlockPos pos) {
        var biomes=dimension==Level.NETHER?NETHER:dimension==Level.END?END:null;
        if(biomes==null)return null;
        var key=level.getBiome(pos).unwrapKey().orElse(null);
        if(key==null)return null;
        var id=key.identifier();
        var row=biomes.get(id.getPath());
        return row!=null&&row.namespace().equals(id.getNamespace())?row:null;
    }

    static WeightedList<SpawnerData> choices(ResourceKey<Level> dimension,ServerLevelAccessor level,BlockPos pos,
                                              MobCategory category,WeightedList<SpawnerData> existing) {
        if(category!=MobCategory.AMBIENT)return existing;
        var habitat=habitat(dimension,level,pos);
        if(habitat==null||!ground(dimension,level,pos))return existing;
        WeightedList.Builder<SpawnerData> choices=null;
        for(var row:TYPES.values()) {
            if(!row.belongs(dimension,habitat)||VanillaWildlife.contains(existing,row.data.type()))continue;
            if(choices==null)choices=WeightedList.<SpawnerData>builder().addAll(existing);
            choices.add(row.data,1);
        }
        return choices==null?existing:choices.build();
    }

    /** The engine checks spawn position, collision and obstruction separately.
     * Eggs and commands keep their normal placement freedom. */
    public static boolean canSpawn(EntityType<?> type,ServerLevelAccessor level,EntitySpawnReason reason,
                                   BlockPos pos,RandomSource random) {
        return reason!=EntitySpawnReason.NATURAL&&reason!=EntitySpawnReason.CHUNK_GENERATION
                ||site(level.getLevel().dimension(),type,level,pos);
    }

    private static boolean site(ResourceKey<Level> dimension,EntityType<?> type,ServerLevelAccessor level,BlockPos pos) {
        var row=TYPES.get(type);
        if(row==null)return false;
        var habitat=habitat(dimension,level,pos);
        if (habitat == null || !row.belongs(dimension, habitat) || !ground(dimension, level, pos)) return false;
        // Flyers need room to lift off. A full-sized sentinel also needs a third cell.
        int clearance = Math.max(row.species.flying ? 2 : 1, (int) Math.ceil(type.getHeight()));
        for (int y = 1; y < clearance; y++) {
            if (!level.getBlockState(pos.above(y)).isAir()) return false;
        }
        return true;
    }

    private static boolean ground(ResourceKey<Level> dimension,ServerLevelAccessor level,BlockPos pos) {
        if(!level.getBlockState(pos).isAir())return false;
        var floor=level.getBlockState(pos.below());
        return dimension==Level.END?floor.is(Blocks.END_STONE):netherFloor(floor);
    }

    private static boolean netherFloor(BlockState floor) {
        return floor.is(Blocks.NETHERRACK)||floor.is(Blocks.BASALT)||floor.is(Blocks.SMOOTH_BASALT)
                ||floor.is(Blocks.BLACKSTONE)||floor.is(Blocks.MAGMA_BLOCK)||floor.is(Blocks.SOUL_SAND)
                ||floor.is(Blocks.SOUL_SOIL)||floor.is(Blocks.WARPED_NYLIUM)||floor.is(Blocks.CRIMSON_NYLIUM)
                ||floor.is(Blocks.NETHER_QUARTZ_ORE)||floor.is(Blocks.NETHER_GOLD_ORE);
    }
}
