package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.NaturalSite;

/** Site checks for vanilla's runtime spawn attempts. No block placement or separate population pass. */
public final class VanillaSiteSpawns {
    private VanillaSiteSpawns() {}

    public static boolean accepts(String id,ServerLevel level,BlockPos pos,boolean planet) {
        if(!level.hasChunkAt(pos)||!level.getBlockState(pos).isAir())return false;
        return switch(id) {
            case "bat_colony","oilbird" -> roost(level,pos);
            case "pocket_gopher" -> {
                if(!GopherContent.digSite(level,pos))yield false;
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

    static boolean roost(LevelReader level,BlockPos pos) {
        return level.getBlockState(pos).isAir()&&level.getBlockState(pos.above()).isSolid()
                &&level.getBlockState(pos.below()).isAir()&&!level.canSeeSky(pos)
                &&level.getRawBrightness(pos,0)<=7;
    }

    /** The delta follows the low bars, while the roof belongs to the surrounding lake.
     * Keep a single flight centre above a dry bar. Colony members rest on actual faces
     * within 18 Manhattan steps of that centre (CaveColonyRenderer.restSites). */
    static boolean deltaRoost(LevelReader level,BlockPos pos,boolean bats) {
        var bar=pos.below(2);
        int limit=Math.min(level.getMaxY(),pos.getY()+13);
        if(bar.getY()<level.getMinY()||pos.getY()+2>limit||!level.hasChunkAt(pos)
                ||!level.getBlockState(pos).isAir()||!level.getBlockState(pos.below()).isAir()
                ||level.canSeeSky(pos)||level.getRawBrightness(pos,0)>7)return false;
        var floor=level.getBlockState(bar);
        if(floor.isAir()||!floor.getFluidState().isEmpty()||!NaturalSite.natural(floor))return false;

        // Leave room for the 2.55-block wheel. Six horizontal steps to the corner leave
        // twelve vertical steps to hanging air, hence at most thirteen to the ceiling.
        var low=pos.offset(-3,-1,-3);
        var high=pos.offset(3,1,3);
        if(!level.hasChunksAt(low,high))return false;
        // A full ticket can precede the completed chunk. Never wait for the far corner.
        if(level instanceof ServerLevel server) {
            for(int x=low.getX()>>4;x<=high.getX()>>4;x++)for(int z=low.getZ()>>4;z<=high.getZ()>>4;z++)
                if(server.getChunkSource().getChunkNow(x,z)==null)return false;
        }
        if(!floor.isFaceSturdy(level,bar,Direction.UP))return false;
        for(var p:BlockPos.betweenClosed(low,high))if(!level.getBlockState(p).isAir())return false;
        var ceiling=pos.above(2);
        while(ceiling.getY()<=limit&&level.getBlockState(ceiling).isAir())ceiling=ceiling.above();
        if(ceiling.getY()>limit||!roost(level,ceiling.below()))return false;
        var roof=level.getBlockState(ceiling);
        if(!roof.getFluidState().isEmpty()||!roof.isFaceSturdy(level,ceiling,Direction.DOWN)
                ||!NaturalSite.natural(roof))return false;
        // A two-block wide body centred on half coordinates intersects three columns.
        for(var p:BlockPos.betweenClosed(pos.offset(-1,1,-1),ceiling.offset(1,-1,1)))
            if(!level.getBlockState(p).isAir())return false;

        // Four bats per ceiling face, two oilbirds per ledge, even for a full flock.
        int needed=bats?30:12;
        var cell=new BlockPos.MutableBlockPos();
        var face=bats?Direction.DOWN:Direction.UP;
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++) {
            cell.setWithOffset(bats?ceiling:bar,x,0,z);
            var support=level.getBlockState(cell);
            if(!support.getFluidState().isEmpty()||!support.isFaceSturdy(level,cell,face)
                    ||!NaturalSite.natural(support))continue;
            cell.move(face);
            if(level.getRawBrightness(cell,0)>7)continue;
            while(cell.getY()>high.getY()&&level.getBlockState(cell).isAir())cell.move(Direction.DOWN);
            if(cell.getY()>high.getY())continue;
            if(--needed==0)return true;
        }
        return false;
    }

    /** Called only for mobs created by NaturalSpawner, after vanilla has finalized the group. */
    public static void prepare(Mob mob,ServerLevel level) {
        var pos=mob.blockPosition();
        if(mob instanceof CaveColony colony)colony.roostHere();
        else if(mob instanceof Termite termite)termite.forageFrom(pos);
        else if(mob instanceof PocketGopher gopher)
            gopher.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
    }

    /** The caller checks distance, collisions and spawn cost at the resulting strip. */
    public static boolean prepareTrail(AntTrail trail,ServerLevel level,BlockPos pos) {
        return trail.placeAt(level,pos);
    }
}
