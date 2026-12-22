package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.HotSprings;
import org.realisticworldgen.planet.PlanetModel;
import java.util.function.Predicate;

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
        return warmTail(group,x,z)&&springs.kind(group,x,z)==HotSprings.Kind.SINTER;
    }

    static boolean warmTail(HotSprings.Group group,int x,int z) {
        return group!=null&&!group.cold()&&distal(group.path(),x,z);
    }

    static boolean crust(ServerLevel level,BlockPos at) {
        return clear(level,at)&&level.canSeeSky(at)&&mineral(level,at);
    }

    private static boolean clear(LevelReader level,BlockPos at) {
        return level.hasChunkAt(at)&&level.getBlockState(at).isAir();
    }

    // Existing clouds only. Zero means sunlight, positive ticks mean wait aloft,
    // and -1 means the mineral patch can no longer support this visit.
    static int shadeTicks(LevelReader level,BlockPos at,int elapsed) {
        if(!clear(level,at))return -1;
        if(level.canSeeSky(at))return 0;
        if(elapsed>=ButterflyCloud.RETURN||!level.getBlockState(at.above()).isAir()
                ||!level.getBlockState(at.above(2)).isAir())return -1;
        return elapsed+20;
    }

    static boolean mineral(LevelReader level,BlockPos at) {
        var state=level.getBlockState(at.below());
        return state.is(WorldgenContent.TRAVERTINE)||state.is(Blocks.CALCITE)||state.is(Blocks.CINNABAR)||state.is(Blocks.SULFUR);
    }

    static boolean puddle(ServerLevel level,BlockPos pos) {
        return patch(level,pos)!=null;
    }

    // Keep the pool identity with the flock. A dry lip must not borrow water from a nearby pond.
    record Patch(HotSprings.Pool bead) {
        static final Patch TRAIL=new Patch(null);

        boolean wet(ServerLevel level,BlockPos at) {
            return bead==null||touchesWater(bead,at,p->level.hasChunkAt(p)
                    &&level.getBlockState(p).is(Blocks.WATER)&&level.getFluidState(p).isSource()
                    &&level.getBlockState(p.above()).isAir());
        }
    }

    static boolean touchesWater(HotSprings.Pool bead,BlockPos at,Predicate<BlockPos> exposed) {
        int x=at.getX(),z=at.getZ();
        if(!bead.bead()||!bead.rim(x,z)||at.getY()<bead.level()+1||at.getY()>bead.level()+2)return false;
        for(var dir:Direction.Plane.HORIZONTAL) {
            int nx=x+dir.getStepX(),nz=z+dir.getStepZ();
            if(bead.water(nx,nz)&&exposed.test(new BlockPos(nx,bead.level(),nz)))return true;
        }
        return false;
    }

    static Patch patch(ServerLevel level,BlockPos pos) {
        if(!crust(level,pos))return null;
        var model=MobSpawns.planet(level);
        if(model==null)return null;
        var springs=HotSprings.of(model);
        int x=pos.getX(),z=pos.getZ();
        var group=springs.nearest(x+.5,z+.5);
        if(!warmTail(group,x,z))return null;
        var kind=springs.kind(group,x,z);
        if(kind==HotSprings.Kind.SINTER)return Patch.TRAIL;
        if(kind!=HotSprings.Kind.RIM||springs.top(group,x,z)+1!=pos.getY())return null;
        int id=springs.pool(group,x,z);
        if(id<0||id>=group.pools().size())return null;
        var patch=new Patch(group.pools().get(id));
        return patch.wet(level,pos)?patch:null;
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
        var springs=HotSprings.of(planet);
        BlockPos margin=null;
        for(int n=0;n<Math.min(8,points-first);n++) {
            int index=(first+(start+n)%(points-first))*2;
            int x=(int)Math.floor(path[index]),z=(int)Math.floor(path[index+1]);
            double distance=Math.hypot(x-at.getX(),z-at.getZ());
            if(distance<8||distance>32||!level.hasChunkAt(new BlockPos(x,0,z))) continue;
            if(!tail(springs,group,x,z)) {
                var kind=springs.kind(group,x,z);
                if(kind==HotSprings.Kind.RIM||margin==null&&kind==HotSprings.Kind.WATER)margin=new BlockPos(x,0,z);
                continue;
            }
            BlockPos pos=new BlockPos(x,Heights.top(level,Heightmap.Types.WORLD_SURFACE,x,z)+1,z);
            if(crust(level,pos))return pos;
        }
        // A centreline station can land in a bead. Only if the sinter search failed,
        // try that one station and its four neighbours, within the original stock ring.
        if(margin==null)return null;
        for(int i=0;i<5;i++) {
            var p=i==0?margin:margin.relative(Direction.from2DDataValue(i-1));
            int x=p.getX(),z=p.getZ();
            double distance=Math.hypot(x-at.getX(),z-at.getZ());
            if(distance<8||distance>32||!level.hasChunkAt(p)||!distal(path,x,z)
                    ||springs.kind(group,x,z)!=HotSprings.Kind.RIM)continue;
            var pos=new BlockPos(x,springs.top(group,x,z)+1,z);
            var site=patch(level,pos);
            if(site!=null&&site.bead()!=null)return pos;
        }
        return null;
    }
}
