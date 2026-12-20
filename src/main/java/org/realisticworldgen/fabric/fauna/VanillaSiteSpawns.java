package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** Site checks for vanilla's runtime spawn attempts. No block placement or separate population pass. */
public final class VanillaSiteSpawns {
    private VanillaSiteSpawns() {}

    public static boolean accepts(String id,ServerLevel level,BlockPos pos,boolean planet) {
        if(!level.hasChunkAt(pos)||!level.getBlockState(pos).isAir())return false;
        return switch(id) {
            case "bat_colony","oilbird" -> level.getBlockState(pos.above()).isSolid()
                    &&level.getBlockState(pos.below()).isAir()&&!level.canSeeSky(pos)
                    &&level.getRawBrightness(pos,0)<=7;
            case "pocket_gopher" -> {
                if(!GopherContent.moundColumn(level,pos))yield false;
                if(!planet)yield true;
                var model=MobSpawns.planet(level);
                yield model!=null&&GopherWorks.habitat(level,model,pos.getX(),pos.getZ());
            }
            case "termite" -> {
                var soil=level.getBlockState(pos.below());
                if(!(soil.is(Blocks.GRASS_BLOCK)||soil.is(Blocks.DIRT)||soil.is(Blocks.COARSE_DIRT))
                        ||!level.canSeeSky(pos)||!TermiteWalk.mayForage(level.getDefaultClockTime(),level.isRainingAt(pos)))
                    yield false;
                if(!planet)yield true;
                var model=MobSpawns.planet(level);
                yield model!=null&&MobSpawns.moundSavannaColumn(model,pos.getX(),pos.getZ());
            }
            case "harvester_ant" -> AntHills.active(level.getDefaultClockTime(),level.isRaining())
                    &&level.canSeeSky(pos)&&(level.getBlockState(pos.below()).is(AntContent.MOUND)
                    ||!planet&&AntTrail.bareGround(level.getBlockState(pos.below())));
            default -> false;
        };
    }

    /** Called only for mobs created by NaturalSpawner, after vanilla has finalized the group. */
    public static void prepare(Mob mob,ServerLevel level) {
        var pos=mob.blockPosition();
        if(mob instanceof CaveColony colony)colony.roostHere();
        else if(mob instanceof Termite termite)termite.forageFrom(pos);
        else if(mob instanceof PocketGopher gopher)
            gopher.setPos(pos.getX()+PocketGopher.PLUG_X,pos.getY(),pos.getZ()+PocketGopher.PLUG_Z);
    }

    /** The caller checks distance, collisions and spawn cost at the resulting strip. */
    public static boolean prepareTrail(AntTrail trail,ServerLevel level,BlockPos pos) {
        return trail.placeAt(level,pos);
    }
}
