package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.HotSprings;
import org.realisticworldgen.planet.PlanetModel;

import java.util.SplittableRandom;

/** One possible scrape per eight-block square with two-block inset. No neighbouring terrain reads. */
public final class MaleoGround {
    private MaleoGround() {}

    static BlockPos sample(long seed,int cellX,int cellZ) {
        var random=new SplittableRandom(seed^0x6a4c9f93473eb21L^341873128712L*cellX^132897987541L*cellZ);
        return new BlockPos(cellX+2+random.nextInt(4),0,cellZ+2+random.nextInt(4));
    }

    static boolean site(HotSprings springs,int x,int z) {
        if(springs==null) return false;
        var group=springs.nearest(x+.5,z+.5);
        return group!=null&&!group.cold()&&springs.kind(group,x,z)==HotSprings.Kind.SCALD;
    }

    static boolean near(PlanetModel model,int x,int z) {
        for(var group:HotSprings.of(model).groups()) {
            if(!group.cold()&&x>=group.minX()-24&&x<=group.maxX()+24
                    &&z>=group.minZ()-24&&z<=group.maxZ()+24) return true;
        }
        return false;
    }

    /** Called after the mineral crust and sulfur dressing, before bird nests. */
    public static void lay(ChunkAccess chunk,PlanetModel model) {
        int x0=chunk.getPos().getMinBlockX(),z0=chunk.getPos().getMinBlockZ();
        if(!near(model,x0+8,z0+8)) return;
        var springs=HotSprings.of(model);
        for(int x=x0;x<x0+16;x+=8)for(int z=z0;z<z0+16;z+=8) {
            var cell=sample(model.seed,x,z);
            int bx=cell.getX(),bz=cell.getZ();
            if(!site(springs,bx,bz))continue;
            int h=Heights.top(chunk,Heightmap.Types.WORLD_SURFACE_WG,bx-x0,bz-z0);
            var pos=cell.atY(h);
            var state=chunk.getBlockState(pos);
            if(!state.is(Blocks.COARSE_DIRT)&&!state.is(Blocks.GRAVEL))continue;
            if(!chunk.getBlockState(pos.above()).isAir())continue;
            chunk.setBlockState(pos,MaleoContent.GROUND.defaultBlockState());
        }
    }

    public static boolean habitat(ServerLevel level,BlockPos at) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&site(HotSprings.of(planet),at.getX(),at.getZ())&&level.canSeeSky(at)
                &&level.isEmptyBlock(at)&&level.getBlockState(at.below()).isSolid();
    }

    static boolean empty(ServerLevel level,BlockPos at) {
        if(!level.hasChunkAt(at))return false;
        var state=level.getBlockState(at);
        return state.is(MaleoContent.GROUND)&&state.getValue(MaleoNestBlock.STAGE)==0&&habitat(level,at.above());
    }

    static BlockPos find(ServerLevel level,BlockPos from) {
        var planet=MobSpawns.planet(level);
        if(planet==null||!near(planet,from.getX(),from.getZ()))return null;
        BlockPos best=null;
        double distance=16*16;
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++) {
            var sample=sample(planet.seed,(from.getX()&~7)+8*i,(from.getZ()&~7)+8*j);
            if(!level.hasChunkAt(sample))continue;
            var at=sample.atY(Heights.top(level,Heightmap.Types.WORLD_SURFACE,sample.getX(),sample.getZ()));
            double d=at.distSqr(from);
            if(d<distance&&empty(level,at)) {best=at;distance=d;}
        }
        return best;
    }
}
