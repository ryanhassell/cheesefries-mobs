package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.HotSprings;
import org.realisticworldgen.planet.PlanetModel;

/** A mineral patch sits only where the final third of a warm runoff trail has actually laid its crust. */
final class ButterflySites {
    private ButterflySites() {}

    static boolean distal(double[] path,int x,int z) {
        if(path.length<6) return false;
        double nearest=2.4*2.4;
        int point=-1;
        for(int i=0;i+1<path.length;i+=2) {
            double dx=x+.5-path[i],dz=z+.5-path[i+1],d=dx*dx+dz*dz;
            if(d<nearest) {nearest=d;point=i/2;}
        }
        return point*3>=2*(path.length/2-1);
    }

    static boolean tail(HotSprings springs,HotSprings.Group group,int x,int z) {
        return group!=null&&!group.cold()&&distal(group.path(),x,z)
                &&springs.kind(group,x,z)==HotSprings.Kind.SINTER;
    }

    static boolean crust(ServerLevel level,BlockPos at) {
        if(!level.hasChunkAt(at)||!level.getBlockState(at).isAir()||!level.canSeeSky(at))return false;
        var state=level.getBlockState(at.below());
        return state.is(WorldgenContent.TRAVERTINE)||state.is(Blocks.CALCITE)||state.is(Blocks.CINNABAR)||state.is(Blocks.SULFUR);
    }

    static boolean puddle(ServerLevel level,BlockPos pos) {
        if(!crust(level,pos)) return false;
        var model=MobSpawns.planet(level);
        if(model==null)return false;
        var springs=HotSprings.of(model);
        int x=pos.getX(),z=pos.getZ();
        return tail(springs,springs.nearest(x+.5,z+.5),x,z);
    }

    static boolean sunny(ServerLevel level,BlockPos at) {
        return SmallFaunaStock.Rules.day(level)&&!level.isRaining()&&!level.isThundering();
    }
    static boolean accepts(ServerLevel level,BlockPos at) {
        return sunny(level,at)&&(puddle(level,at)||MobSpawns.inBloom(level,at));
    }

    // A coarse habitat screen for the stock's 16-block cell cache. No block or chunk lookups.
    static HotSprings.Group runoff(PlanetModel model,int x,int z,int radius) {
        for(var g:HotSprings.of(model).groups()) {
            if(g.cold()||x<g.minX()-radius||x>g.maxX()+radius||z<g.minZ()-radius||z>g.maxZ()+radius)continue;
            double[] path=g.path();
            if(path.length<6)continue;
            for(int i=(path.length/2-1)*2;i*3>=2*(path.length-2);i-=2)
                if(Math.abs(x-path[i])<=radius&&Math.abs(z-path[i+1])<=radius)return g;
        }
        return null;
    }

    static boolean habitat(PlanetModel model,int x,int z) {
        return runoff(model,x,z,42)!=null||MobSpawns.bloomColumn(model,x,z);
    }

    /** Try a runoff station near the player before the usual random flower search. */
    static BlockPos station(ServerLevel level,PlanetModel planet,BlockPos at,RandomSource random) {
        var group=runoff(planet,at.getX(),at.getZ(),34);
        if(group==null)return null;
        double[] path=group.path();
        int points=path.length/2,first=(2*(points-1)+2)/3;
        int start=random.nextInt(points-first);
        for(int n=0;n<Math.min(8,points-first);n++) {
            int index=(first+(start+n)%(points-first))*2;
            int x=(int)Math.floor(path[index]),z=(int)Math.floor(path[index+1]);
            double distance=Math.hypot(x-at.getX(),z-at.getZ());
            if(distance<8||distance>32||!level.hasChunkAt(new BlockPos(x,0,z))) continue;
            if(!tail(HotSprings.of(planet),group,x,z)) continue;
            BlockPos pos=new BlockPos(x,Heights.top(level,Heightmap.Types.WORLD_SURFACE,x,z)+1,z);
            if(crust(level,pos))return pos;
        }
        return null;
    }
}
