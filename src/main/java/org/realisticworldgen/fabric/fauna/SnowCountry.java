package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.WildlifeGround;
import org.realisticworldgen.planet.Glaciers;
import org.realisticworldgen.planet.IceShelves;
import org.realisticworldgen.planet.PlanetModel;

/** The climate determines the range. Only the actual surface can make a safe den. */
final class SnowCountry {
    private SnowCountry() {}

    // Some glassy ice blocks disallow ordinary ground spawns. Keep the vanilla position
    // adjustment, including snow dustings, and admit only a solid, empty, dry ice top.
    static final SpawnPlacementType GROUND=new SpawnPlacementType() {
        @Override public BlockPos adjustSpawnPosition(LevelReader view,BlockPos at) {
            return SpawnPlacementTypes.ON_GROUND.adjustSpawnPosition(view,at);
        }
        @Override public boolean isSpawnPositionOk(LevelReader view,BlockPos at,EntityType<?> type) {
            return SpawnPlacementTypes.ON_GROUND.isSpawnPositionOk(view,at,type)
                    ||view.getWorldBorder().isWithinBounds(at)&&frostlingSite(view,at);
        }
    };

    static boolean polar(String id) {
        return switch(id) {
            case "glacier","ice_shelf","patterned_ground","thermokarst" -> true;
            default -> false;
        };
    }

    static boolean coldBiome(float baseTemperature) {return baseTemperature<=.25F;}

    static boolean stoatColumn(PlanetModel planet,int x,int z) {
        // Unlike a large grazer, a stoat needs neither open pasture nor a flat stretch of dry ground.
        return MobSpawns.thermal(planet,x,z)<=MobSpawns.BOREAL_GONE||frostlingColumn(planet,x,z);
    }

    // Stock probes have no surface Y yet. Sample the actual ground, even when the player is
    // underground, and keep the biome lookup's neighbouring quart cells in loaded chunks.
    static boolean stoatSurfaceBiome(ServerLevelAccessor level,int x,int z) {
        if(!level.hasChunksAt(x-2,z-2,x+2,z+2))return false;
        int y=Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        return VanillaHabitats.accepts("stoat",VanillaWildlife.biome(level,new BlockPos(x,y,z)));
    }

    static boolean frostlingColumn(PlanetModel planet,int x,int z) {
        // A floating shelf's surface can be hundreds of blocks above the ocean bed.
        var shelf=IceShelves.of(planet).at(x,z);
        return shelf!=null&&shelf.part()!=IceShelves.Part.BERG||Glaciers.of(planet).at(x,z)!=null;
    }

    static boolean natural(String id,ServerLevelAccessor level,BlockPos pos) {
        if(level.getLevel().dimension()!=Level.OVERWORLD)return false;
        var planet=MobSpawns.planet(level);
        boolean stoat=id.equals("stoat");
        if(planet==null) {
            if(!VanillaHabitats.accepts(id,VanillaWildlife.biome(level,pos)))return false;
        } else if(stoat) {
            if(!stoatColumn(planet,pos.getX(),pos.getZ())&&!VanillaHabitats.accepts(id,VanillaWildlife.biome(level,pos)))return false;
        } else if(!iceCave(level,pos)&&!frostlingColumn(planet,pos.getX(),pos.getZ()))return false;
        return stoat?stoatSite(level,pos):frostlingSite(level,pos);
    }

    static boolean iceOrSnow(BlockState floor) {
        return floor.is(BlockTags.ICE)||floor.is(BlockTags.SNOW)||MobSpawns.iceTop(floor);
    }

    static boolean rock(BlockState floor) {
        return floor.is(BlockTags.BASE_STONE_OVERWORLD)||floor.is(Blocks.GRAVEL)||floor.is(Blocks.COBBLESTONE);
    }

    private static boolean surface(LevelReader level,BlockPos pos,String id,BlockState floor) {
        var feet=level.getBlockState(pos);
        return (feet.isAir()||VanillaWildlife.snowAtFeet(id,feet))&&level.getBlockState(pos.above()).isAir()
                &&floor.getFluidState().isEmpty()&&floor.isFaceSturdy(level,pos.below(),Direction.UP)
                &&!floor.is(Blocks.POWDER_SNOW)
                &&(Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos.getX(),pos.getZ())<=pos.getY()+1
                    ||id.equals("frostling")&&iceCave(level,pos));
    }

    private static boolean iceCave(LevelReader level,BlockPos pos) {
        return level.getBiome(pos).is(net.minecraft.world.level.biome.Biomes.ICE_CAVES);
    }

    static boolean stoatSite(LevelReader level,BlockPos pos) {
        var floor=level.getBlockState(pos.below());
        // Brittle crevasse roofs can shatter on the first step. Keep ice over water eligible.
        if(floor.is(Blocks.BRITTLE_ICE)&&level.getBlockState(pos.below(2)).isAir())return false;
        return (floor.is(BlockTags.DIRT)||floor.is(BlockTags.GRASS_BLOCKS)||rock(floor)||iceOrSnow(floor)||floor.is(BlockTags.SAND)
                ||floor.is(org.realisticworldgen.fabric.WorldgenContent.FROZEN_PEAT))&&surface(level,pos,"stoat",floor);
    }

    static boolean frostlingSite(LevelReader level,BlockPos pos) {
        var floor=level.getBlockState(pos.below());
        return iceOrSnow(floor)&&!WildlifeGround.brittleDrop(level,pos,floor)&&surface(level,pos,"frostling",floor);
    }
}
