package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;

/** SF2-25. The same single hop at mid-surface, with a preference for riding the wash across the waterline. */
final class MoleCrabSwash {
    private MoleCrabSwash() {}

    static AABB crowdBox(BlockPos cell) {
        return new AABB(cell).inflate(MoleCrab.CROWD_BOX-.5,.5,MoleCrab.CROWD_BOX-.5);
    }

    static boolean ready(LevelReader level,BlockPos cell,int radius) {
        return level.hasChunksAt(cell.offset(-radius,0,-radius),cell.offset(radius,0,radius));
    }

    static boolean accepts(LevelAccessor level,BlockPos cell) {
        if(MobSpawns.planet(level)!=null)
            return ready(level,cell,1)&&MobSpawns.inSwash(level,cell);

        // Without a planet the stock uses vanilla beaches. Stay on the exposed lip or in the first water cell.
        var sand=cell.below();
        int sea=level.getSeaLevel();
        if(sand.getY()<sea-2||sand.getY()>sea||!level.hasChunkAt(cell))return false;
        var bed=level.getBlockState(sand);
        if(!bed.is(Blocks.SAND)&&!bed.is(Blocks.RED_SAND)&&!bed.is(Blocks.GRAVEL)&&!bed.is(Blocks.CLAY))return false;
        var at=level.getBlockState(cell);
        if((!at.isAir()&&!at.is(Blocks.WATER))||!level.getBlockState(cell.above()).isAir())return false;
        // The zoomed biome lookup also samples nearby quart columns.
        if(!ready(level,cell,4)||!level.getBiome(cell).is(Biomes.BEACH))return false;
        if(at.is(Blocks.WATER))return true;
        for(var side:Direction.Plane.HORIZONTAL)if(level.getBlockState(sand.relative(side)).is(Blocks.WATER))return true;
        return false;
    }

    // A hop spans at most a 3 by 2 rectangle. Do not cross a wall or cut a closed corner.
    static boolean clear(LevelReader level,BlockPos from,BlockPos to) {
        int y=Math.max(from.getY(),to.getY());
        var a=new BlockPos(from.getX(),y,from.getZ());
        var b=new BlockPos(to.getX(),y,to.getZ());
        for(var pos:BlockPos.betweenClosed(a,b)) {
            if(!level.hasChunkAt(pos))return false;
            var state=level.getBlockState(pos);
            if(!state.isAir()&&!state.is(Blocks.WATER))return false;
        }
        return true;
    }

    static BlockPos pick(LevelReader level,BlockPos here,UUID id,RandomSource random,Spots.Claims claims,long now,
                         Predicate<BlockPos> swash,Predicate<BlockPos> crowded) {
        if(!level.hasChunkAt(here))return null;
        var start=level.getBlockState(here);
        if(!start.isAir()&&!start.is(Blocks.WATER))return null;
        var origin=here.below();
        var candidates=Spots.scan(new Spots.LevelEnv(level),origin,MoleCrab.HOP_MAX,MoleCrab.HOP_UP_DOWN,random,sand->{
            var cell=sand.above();
            return MoleCrab.hopRange(here,cell)&&claims.free(sand,MoleCrab.CLAIM_KIND,id,1,now)
                    &&swash.test(cell)&&clear(level,here,cell)&&!crowded.test(cell);
        },MoleCrab.HOP_CANDIDATES);
        boolean wet=start.is(Blocks.WATER);
        var wash=candidates.stream().filter(sand->level.getBlockState(sand.above()).is(Blocks.WATER)!=wet).toList();
        var got=Spots.pick(random,wash.isEmpty()?candidates:wash,sand->
                -Math.abs(sand.getY()-origin.getY())+.4*Math.sqrt(sand.distSqr(origin)),1.0);
        if(got==null||!claims.claim(got,MoleCrab.CLAIM_KIND,id,1,now))return null;
        return got.above();
    }
}
