package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;

/** Land habitats available to vanilla's runtime spawner on planet worlds. */
public final class VanillaLandSpawns {
    private VanillaLandSpawns() {}

    public static List<LandStock.Row> rows() {return LandStock.rows();}

    /** Rows without a Mobs biome registration. The caller must also check the current biome's
     *  entries because prairie_potholes supplies its own duck and data packs can add others. */
    public static boolean isStockOnly(LandStock.Row row) {
        return switch(row.name()) {
            case "duck","platypus",
                 "white rhinoceros","wildebeest","plains zebra","springbok","gerenuk","gemsbok",
                 "secretarybird","spotted_hyena","crested_porcupine","african_wild_dog","maned_wolf",
                 "grass_mouse","satin_bowerbird","superb_lyrebird","three_toed_sloth","malayan_colugo",
                 "spectacled_flying_fox","southern_cassowary","kakapo","rhinoceros_hornbill","jaguar",
                 "leafcutter_ant","shoebill","common_basilisk","gharial","american_white_pelican",
                 "alligator_snapping_turtle","australian_lungfish","red_crowned_crane","fishing_cat",
                 "glass_frog","african_jacana","bearded_vulture","american_pika","mountain_goat",
                 "atlantic_puffin","texas_horned_lizard","thorny_devil","greater_roadrunner",
                 "lesser_egyptian_jerboa","capybara","tapir","anaconda","komodo_dragon","tiger",
                 "okapi","bighorn_sheep","yak","red_kangaroo","meerkat","marmot","lion","giraffe",
                 "ostrich" -> true;
            default -> false;
        };
    }

    /** Test the position vanilla chose, without moving it or rolling the registered spawn predicate.
     *  Reject unsuitable heights before sampling a potentially expensive habitat on the planet. */
    public static boolean accepts(LandStock.Row row,ServerLevel level,PlanetModel planet,BlockPos pos) {
        if(planet==null||!row.when().allows(level.isDarkOutside())||!level.hasChunkAt(pos)) return false;
        int x=pos.getX(),z=pos.getZ();
        boolean suitable=switch(row.name()) {
            case "american_white_pelican","alligator_snapping_turtle","australian_lungfish" ->
                    level.getFluidState(pos).is(FluidTags.WATER)&&level.getBlockState(pos.above()).isAir();
            case "three_toed_sloth","spectacled_flying_fox","malayan_colugo" -> {
                var branch=level.getBlockState(pos.above());
                yield (branch.is(BlockTags.LOGS)||branch.is(BlockTags.LEAVES))
                        &&level.getBlockState(pos).isAir()&&level.getBlockState(pos.below()).isAir();
            }
            case "hippo" -> level.getFluidState(pos).is(FluidTags.WATER)
                    &&pos.getY()==Heights.free(level,Heightmap.Types.OCEAN_FLOOR,x,z);
            case "duck" -> pos.getY()==Heights.free(level,Heightmap.Types.MOTION_BLOCKING,x,z);
            default -> level.getBlockState(pos.below()).isSolid()
                    &&pos.getY()==Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        };
        return suitable&&row.domain().at(planet,x,z);
    }
}
